package caveqol.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Mappa del Fast Travel: posti scoperti (righe "map ..." di qol_map.sk), immagine
 * della caverna e nebbia sul resto. Non dipende dalla schermata (MapScreen): qualsiasi
 * riquadro può disegnarla con draw.
 */
public final class CaveMap {
	/**
	 * Zona del mondo coperta da textures/map/cave.png: angolo a nord-ovest e misure in
	 * blocchi. I pixel per blocco si ricavano dalla larghezza dell'immagine.
	 */
	static final int X0 = -330;
	static final int Z0 = -285;
	static final int W = 620;
	static final int H = 572;

	private static final Identifier FILE = id("textures/map/cave.png");
	private static final Identifier MAP = id("map/cave");
	private static final Identifier FOG = id("map/fog");
	/** La nebbia continua per questi blocchi oltre la mappa, per le finestre larghe. */
	private static final int MARGIN = 160;
	/** Blocchi per pixel della nebbia. */
	private static final int STEP = 2;
	private static final int FW = (W + 2 * MARGIN) / STEP;
	private static final int FH = (H + 2 * MARGIN) / STEP;
	/** Nuvole: due strati che si ripetono, larghi così tanti pixel di nebbia. */
	private static final int BIG = 480;
	private static final int SMALL = 384;
	private static final long FRAME = 50_000_000L;

	/** far = secondo punto {x, z}, il centro vero di una zona in cui si arriva dal bordo; può mancare. */
	record Place(String key, String icon, double x, double y, double z, int color, String name, double[] far) {
	}

	/** Colori dei codici &0-&f, per un posto senza un colore suo. */
	private static final int[] LEGACY = {0x5A5A64, 0x5555FF, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x7D7D87, 0x7878FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

	static List<Place> places = List.of();
	static int total;
	/** Un membro del party (blu) o della guild (verde), riga "mates": da (fx, fz) a (x, z) in un secondo. */
	private record Mate(String name, boolean party, double fx, double fz, double x, double z, long at) {
	}

	private static List<Mate> mates = List.of();
	private static List<Place> newPlaces;
	/** Punti della nebbia: quelli dei posti scoperti (anche due per posto) e quelli da scoprire. */
	private static List<double[]> known = List.of();
	private static List<double[]> dark = List.of();
	private static List<double[]> newKnown;
	private static List<double[]> newDark;

	private static Texture map;
	private static Texture fog;
	/** Quanto si vede ogni punto, da 0 a 1. */
	private static float[] clear;
	/** Somme di quello che si vede, per contare in fretta la nebbia di un rettangolo. */
	private static int[] sums;
	private static float[] big;
	private static float[] small;
	private static long drawn;
	/** Colore del vuoto intorno alla caverna. */
	private static int empty = 0xFF0C0C10;

	private CaveMap() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, path);
	}

	/** Texture nostra: si può scegliere se sfumare i pixel. */
	private static final class Texture extends DynamicTexture {
		Texture(String name, NativeImage image) {
			super(() -> name, image);
		}

		void smooth(boolean on) {
			sampler = RenderSystem.getSamplerCache().getClampToEdge(on ? FilterMode.LINEAR : FilterMode.NEAREST);
		}
	}

	static void handle(String line) {
		String[] head = line.split(" ", 2);
		String rest = head.length > 1 ? head[1].strip() : "";
		if (head[0].equals("begin")) {
			String[] w = rest.split(" ");
			total = Integer.parseInt(w[0]);
			newPlaces = new ArrayList<>();
			newKnown = new ArrayList<>();
			newDark = new ArrayList<>();
			return;
		}
		if (newPlaces == null) {
			return;
		}
		switch (head[0]) {
			case "place" -> {
				String[] p = rest.split("\\|", 8);
				String name = p[7].replaceAll("[&§][0-9a-fk-orA-FK-OR]", "");
				int color = 0xFFFFFF;
				if (!p[5].equals("-")) {
					color = Integer.parseInt(p[5], 16);
				} else if (p[7].length() > 1 && "&§".indexOf(p[7].charAt(0)) >= 0) {
					color = LEGACY[Math.max(0, Character.digit(p[7].charAt(1), 16))];
				}
				newPlaces.add(new Place(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4]), color, name, p[6].equals("-") ? null : point(p[6])));
				newKnown.add(new double[] {Double.parseDouble(p[2]), Double.parseDouble(p[4])});
				if (!p[6].equals("-")) {
					newKnown.add(point(p[6]));
				}
			}
			case "dark" -> {
				for (String s : rest.split(" ")) {
					newDark.add(point(s));
				}
			}
			case "end" -> {
				boolean same = clear != null && same(known, newKnown) && same(dark, newDark);
				places = List.copyOf(newPlaces);
				known = newKnown;
				dark = newDark;
				newPlaces = null;
				newKnown = null;
				newDark = null;
				load();
				if (!same) {
					uncover();
				}
				// "end quiet" aggiorna solo i dati, senza aprire la schermata
				if (!rest.equals("quiet")) {
					TreeData.show(new MapScreen());
				}
			}
			default -> CaveQol.LOGGER.warn("Riga sconosciuta per la mappa: {}", head[0]);
		}
	}

	private static double[] point(String text) {
		String[] v = text.split(",");
		return new double[] {Double.parseDouble(v[0]), Double.parseDouble(v[1])};
	}

	/** Stessi punti, in qualunque ordine. */
	private static boolean same(List<double[]> a, List<double[]> b) {
		return a.stream().map(Arrays::toString).sorted().toList().equals(b.stream().map(Arrays::toString).sorted().toList());
	}

	static List<String> keys(List<Place> list) {
		return list.stream().map(Place::key).sorted().toList();
	}

	private static void load() {
		if (fog != null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		NativeImage image;
		try (InputStream in = mc.getResourceManager().getResourceOrThrow(FILE).open()) {
			image = NativeImage.read(in);
			empty = 0xFF000000 | image.getPixel(0, 0);
		} catch (IOException e) {
			CaveQol.LOGGER.error("Mappa mancante", e);
			image = new NativeImage(W, H, true);
		}
		map = new Texture("Cave map", image);
		mc.getTextureManager().register(MAP, map);
		fog = new Texture("Cave map fog", new NativeImage(FW, FH, true));
		fog.smooth(true);
		mc.getTextureManager().register(FOG, fog);
		Random r = new Random(4);
		big = cloud(new Noise(r, BIG / 15), BIG, 15);
		small = cloud(new Noise(r, SMALL / 6), SMALL, 6);
	}

	/** Rumore morbido da -0,5 a 0,5 che si ripete ogni n caselle. */
	private static final class Noise {
		private final float[] v;
		private final int n;

		Noise(Random r, int n) {
			this.n = n;
			v = new float[n * n];
			for (int i = 0; i < v.length; i++) {
				v[i] = r.nextFloat() - 0.5f;
			}
		}

		float at(float x, float y) {
			int i = (int) Math.floor(x);
			int j = (int) Math.floor(y);
			float a = x - i;
			float b = y - j;
			a = a * a * (3 - 2 * a);
			b = b * b * (3 - 2 * b);
			int i0 = Math.floorMod(i, n);
			int i1 = (i0 + 1) % n;
			int j0 = Math.floorMod(j, n) * n;
			int j1 = (j0 + n) % (n * n);
			float up = v[j0 + i0] + (v[j0 + i1] - v[j0 + i0]) * a;
			float down = v[j1 + i0] + (v[j1 + i1] - v[j1 + i0]) * a;
			return up + (down - up) * b;
		}
	}

	private static float[] cloud(Noise noise, int size, int cell) {
		float[] out = new float[size * size];
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				out[y * size + x] = noise.at((float) x / cell, (float) y / cell);
			}
		}
		return out;
	}

	private static double nearest(double x, double z, double[][] list) {
		double best = Double.MAX_VALUE;
		for (double[] p : list) {
			best = Math.min(best, (p[0] - x) * (p[0] - x) + (p[1] - z) * (p[1] - z));
		}
		return list.length == 0 ? 1e6 : Math.sqrt(best);
	}

	/**
	 * Si vede quello che è più vicino a un posto scoperto che a uno da scoprire, fino a
	 * circa 110 blocchi, con i bordi mossi e sfumati (tools/map_preview.py, "vis").
	 */
	private static void uncover() {
		Random r = new Random(4);
		Noise wide = new Noise(r, 64);
		Noise fine = new Noise(r, 128);
		double[][] found = known.toArray(double[][]::new);
		double[][] other = dark.toArray(double[][]::new);
		clear = new float[FW * FH];
		sums = new int[(FW + 1) * (FH + 1)];
		for (int j = 0; j < FH; j++) {
			for (int i = 0; i < FW; i++) {
				float bx = (i + 0.5f) * STEP;
				float bz = (j + 0.5f) * STEP;
				double near = nearest(X0 - MARGIN + bx, Z0 - MARGIN + bz, found);
				double far = nearest(X0 - MARGIN + bx, Z0 - MARGIN + bz, other);
				double wave = wide.at(bx / 24, bz / 24) * 26 + fine.at(bx / 9, bz / 9) * 12;
				float v = found.length == 0 ? 0 : (float) (Math.clamp((far - near + wave + 14) / 26, 0, 1) * (other.length == 0 ? 1 : Math.clamp((110 - near + wave) / 26, 0, 1)));
				// oltre il bordo dell'immagine c'è solo nebbia, che comincia poco prima
				float out = Math.max(Math.max(MARGIN - bx, bx - MARGIN - W), Math.max(MARGIN - bz, bz - MARGIN - H));
				v *= Math.clamp((-1 - out) / 10, 0f, 1f);
				clear[j * FW + i] = v;
				int at = (j + 1) * (FW + 1) + i + 1;
				sums[at] = (v > 0.5f ? 1 : 0) + sums[at - 1] + sums[at - FW - 1] - sums[at - FW - 2];
			}
		}
		drawn = 0;
	}

	/** Il giocatore è nel mondo della mappa (cave è il mondo principale). */
	static boolean here() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD;
	}

	/** "p|nome|x|z ;; g|nome|x|z" o "-" */
	static void handleMates(String line) {
		List<Mate> now = new ArrayList<>();
		long time = Util.getMillis();
		for (String part : line.split(" ;; ")) {
			String[] p = part.split("\\|");
			if (p.length == 4) {
				double x = Double.parseDouble(p[2]);
				double z = Double.parseDouble(p[3]);
				double[] from = {x, z};
				for (Mate m : mates) {
					double[] was = at(m);
					// oltre questa distanza è un teletrasporto
					if (m.name().equals(p[1]) && Math.hypot(was[0] - x, was[1] - z) < 40) {
						from = was;
					}
				}
				now.add(new Mate(p[1], p[0].equals("p"), from[0], from[1], x, z, time));
			}
		}
		// il party per ultimo: sta sopra
		now.sort(java.util.Comparator.comparing(Mate::party));
		mates = List.copyOf(now);
	}

	private static double[] at(Mate m) {
		float t = Math.clamp((Util.getMillis() - m.at()) / 1000f, 0f, 1f);
		return new double[] {m.fx() + (m.x() - m.fx()) * t, m.fz() + (m.z() - m.fz()) * t};
	}

	static void reset() {
		mates = List.of();
	}

	interface Dot {
		void draw(double x, double z, int color);
	}

	/** Blu il party, verde la guild. Chi è vicino si muove come lo si vede in gioco. */
	static void mates(Dot dot) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		float part = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (Mate m : mates) {
			double[] at = at(m);
			for (Player p : mc.level.players()) {
				if (p.getGameProfile().name().equals(m.name())) {
					at = new double[] {p.getPosition(part).x, p.getPosition(part).z};
				}
			}
			dot.draw(at[0], at[1], m.party() ? 0xFF4F8CFF : 0xFF55FF55);
		}
	}

	static void dot(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000);
		g.fill(x - 2, y - 2, x + 2, y + 2, color);
	}

	/** Il posto più vicino tra quelli scoperti, o null se è lontano o qui c'è ancora la nebbia. */
	static Place zone(double x, double z) {
		if (seen(x - 2, z - 2, x + 2, z + 2) < 0.5f) {
			return null;
		}
		Place best = null;
		double near = 75;
		for (Place p : places) {
			double d = Math.hypot(p.x() - x, p.z() - z);
			if (p.far() != null) {
				d = Math.min(d, Math.hypot(p.far()[0] - x, p.far()[1] - z));
			}
			if (d < near) {
				near = d;
				best = p;
			}
		}
		return best;
	}

	/** I dati sono arrivati: prima di allora draw, seen ed explored non si possono usare. */
	static boolean ready() {
		return clear != null;
	}

	/**
	 * Mappa e nebbia in un riquadro, con il punto (cx, cz) del mondo al centro e zoom =
	 * pixel dell'interfaccia per blocco. Il ritaglio (scissor) lo mette chi chiama.
	 */
	static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float zoom, double cx, double cz) {
		draw(g, x, y, w, h, zoom, cx, cz, null);
	}

	/** @param over disegno grande come la mappa, sopra la nebbia; può mancare */
	private static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float zoom, double cx, double cz, Identifier over) {
		// tutto scoperto: la nebbia non serve
		boolean clean = drawn != 0 && seen(cx - w / 2f / zoom, cz - h / 2f / zoom, cx + w / 2f / zoom, cz + h / 2f / zoom) > 0.999f;
		prepare(zoom * Minecraft.getInstance().getWindow().getGuiScale(), clean);
		g.fill(x, y, x + w, y + h, empty);
		g.pose().pushMatrix();
		g.pose().translate(x + w / 2f, y + h / 2f);
		g.pose().scale(zoom, zoom);
		g.pose().translate((float) (X0 - cx), (float) (Z0 - cz));
		g.blit(RenderPipelines.GUI_TEXTURED, MAP, 0, 0, 0, 0, W, H, W, H);
		if (!clean) {
			g.nextStratum();
			int fw = W + 2 * MARGIN;
			int fh = H + 2 * MARGIN;
			g.blit(RenderPipelines.GUI_TEXTURED, FOG, -MARGIN, -MARGIN, 0, 0, fw, fh, fw, fh);
		}
		if (over != null) {
			g.nextStratum();
			g.blit(RenderPipelines.GUI_TEXTURED, over, 0, 0, 0, 0, W, H, W, H);
		}
		g.pose().popMatrix();
	}

	/** Scheda Fishing di JEI: tutta la caverna, con la nebbia e un lago acceso. */
	public static void lake(GuiGraphicsExtractor g, int x, int y, int w, String lake) {
		int h = Math.round((float) w * H / W);
		if (!ready()) {
			g.fill(x, y, x + w, y + h, 0xFF0C0C10);
			return;
		}
		g.enableScissor(x, y, x + w, y + h);
		draw(g, x, y, w, h, (float) w / W, X0 + W / 2.0, Z0 + H / 2.0, id("textures/map/lake_" + lake + ".png"));
		g.disableScissor();
	}

	/** Punto del mondo -> pixel dell'interfaccia, con gli stessi valori dati a draw. */
	static double screenX(double worldX, int x, int w, float zoom, double cx) {
		return x + w / 2.0 + (worldX - cx) * zoom;
	}

	static double screenY(double worldZ, int y, int h, float zoom, double cz) {
		return y + h / 2.0 + (worldZ - cz) * zoom;
	}

	/** Prima di disegnare: fa scorrere le nuvole e sceglie come ingrandire la mappa. */
	private static void prepare(float pixelsPerBlock, boolean clean) {
		int width = map.getPixels().getWidth();
		// rimpicciolita o quasi alla sua misura si sfuma, ingrandita restano i pixel netti
		map.smooth(pixelsPerBlock * W / width < 1.5f);
		long now = Util.getNanos();
		// nella minimappa la nebbia si muove più di rado: sta sempre accesa
		if (clean || drawn != 0 && now - drawn < (Minecraft.getInstance().gui.screen() instanceof MapScreen ? FRAME : 5 * FRAME)) {
			return;
		}
		drawn = now;
		double t = now / 1e9;
		// uno strato va verso est, l'altro verso nord
		float a = (float) (t * 2 % BIG);
		float b = (float) (t * 1.2 % SMALL);
		int ai = (int) a;
		int bi = (int) b;
		float af = a - ai;
		float bf = b - bi;
		NativeImage out = fog.getPixels();
		for (int j = 0; j < FH; j++) {
			int bigRow = j % BIG * BIG;
			int row0 = (j + bi) % SMALL * SMALL;
			int row1 = (j + bi + 1) % SMALL * SMALL;
			for (int i = 0; i < FW; i++) {
				int alpha = Math.round(255 * (1 - clear[j * FW + i]));
				float v = 1;
				if (alpha > 0) {
					int x1 = (i - ai + BIG) % BIG;
					int x0 = (x1 + BIG - 1) % BIG;
					int s = i % SMALL;
					v += 0.9f * (big[bigRow + x1] * (1 - af) + big[bigRow + x0] * af) + 0.5f * (small[row0 + s] * (1 - bf) + small[row1 + s] * bf);
				}
				int gray = (int) (0x1A * v);
				out.setPixel(i, j, alpha << 24 | gray << 16 | gray << 8 | (int) (0x22 * v));
			}
		}
		fog.upload();
	}

	/** Parte del rettangolo (in blocchi) senza nebbia, da 0 a 1. */
	static float seen(double x0, double z0, double x1, double z1) {
		int a = cell(x0 - X0, FW);
		int b = cell(z0 - Z0, FH);
		int c = Math.max(a + 1, cell(x1 - X0, FW));
		int d = Math.max(b + 1, cell(z1 - Z0, FH));
		c = Math.min(c, FW);
		d = Math.min(d, FH);
		int n = sums[d * (FW + 1) + c] - sums[b * (FW + 1) + c] - sums[d * (FW + 1) + a] + sums[b * (FW + 1) + a];
		return (float) n / Math.max(1, (c - a) * (d - b));
	}

	private static int cell(double blocks, int max) {
		return Math.clamp((int) ((blocks + MARGIN) / STEP), 0, max - 1);
	}

	/** Rettangolo in blocchi {x0, z0, x1, z1} con la parte di caverna già esplorata e i suoi posti. */
	static double[] explored() {
		NativeImage image = map.getPixels();
		int[] cols = new int[FW];
		int[] rows = new int[FH];
		int count = 0;
		int back = image.getPixel(0, 0);
		for (int j = 0; j < FH; j++) {
			for (int i = 0; i < FW; i++) {
				int bx = i * STEP - MARGIN;
				int bz = j * STEP - MARGIN;
				if (clear[j * FW + i] <= 0.5f || bx < 0 || bz < 0 || bx >= W || bz >= H) {
					continue;
				}
				int c = image.getPixel(bx * image.getWidth() / W, bz * image.getHeight() / H);
				// il vuoto ha il colore dell'angolo dell'immagine
				if (Math.max(Math.abs((c >> 16 & 255) - (back >> 16 & 255)), Math.max(Math.abs((c >> 8 & 255) - (back >> 8 & 255)), Math.abs((c & 255) - (back & 255)))) > 20) {
					cols[i]++;
					rows[j]++;
					count++;
				}
			}
		}
		double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		if (count > 0) {
			box[0] = X0 - MARGIN + edge(cols, count, false) * STEP;
			box[1] = Z0 - MARGIN + edge(rows, count, false) * STEP;
			box[2] = X0 - MARGIN + edge(cols, count, true) * STEP;
			box[3] = Z0 - MARGIN + edge(rows, count, true) * STEP;
		}
		for (Place p : places) {
			box[0] = Math.min(box[0], p.x());
			box[1] = Math.min(box[1], p.z());
			box[2] = Math.max(box[2], p.x());
			box[3] = Math.max(box[3], p.z());
		}
		return box;
	}

	/** Dove comincia (o finisce) la parte piena, senza contare i pezzetti isolati. */
	private static int edge(int[] list, int count, boolean last) {
		int left = count / 200;
		for (int k = 0; k < list.length; k++) {
			int i = last ? list.length - 1 - k : k;
			left -= list[i];
			if (left < 0) {
				return last ? i + 1 : i;
			}
		}
		return 0;
	}
}
