package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Fast Travel sulla mappa (dati in CaveMap): rotella = zoom, trascinando si sposta, clic
 * su un posto = ci si va, clic destro = bussola. A destra l'elenco dei posti scoperti.
 */
public final class MapScreen extends Screen {
	private static final int BACK = 0xFF08080A;
	private static final int EDGE = 0xFF5C5C68;
	private static final int SIDE = 0xFF121216;
	private static final int TILE = 0xFF1C1C22;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int DIM = 0xFF77777F;
	private static final int GOLD = 0xFFFFAA00;
	private static final int AQUA = 0xFF55FFFF;
	private static final int ROW = 14;
	private static final int LIST = 31;
	/** Distanza minima tra i centri di due icone. */
	private static final float APART = 22;
	private static final float MAX_ZOOM = 5;
	/** Aprendola su una zona piccola non ingrandisce più di così. */
	private static final float MAX_FIT = 2.5f;

	private final List<CaveMap.Place> places = CaveMap.places;
	/** Centro delle icone, in pixel dall'origine del mondo, per lo zoom "spread". */
	private final float[][] tiles = new float[places.size()][2];
	private float spread = -1;
	private boolean placed;

	private int x;
	private int y;
	private int w;
	private int h;
	private int sideX;
	private int sideW;
	/** Pixel dell'interfaccia per blocco e punto del mondo al centro. */
	private float zoom;
	private double cx;
	private double cz;
	private int scroll;

	private CaveMap.Place hover;
	private CaveMap.Place pressed;
	private boolean pan;
	private boolean moved;
	private double pressX;
	private double pressY;
	private double fromX;
	private double fromZ;
	private boolean leaving;

	MapScreen() {
		super(Component.literal("Cave Map"));
	}

	@Override
	protected void init() {
		sideW = Math.clamp(width * 23 / 100, 146, 176);
		h = height - 26;
		// non troppo più larga o più alta della mappa: oltre c'è solo nebbia
		w = Math.min(width - 26 - 10 - sideW, Math.round(h * 1.55f));
		h = Math.min(h, Math.round(w * 1.2f));
		x = (width - w - 10 - sideW) / 2;
		y = (height - h) / 2;
		sideX = x + w + 10;
		pan = false;
		pressed = null;
		scroll = Math.clamp(scroll, 0, Math.max(0, places.size() - rows()));
		if (!placed) {
			placed = true;
			Config c = Config.get();
			List<String> known = CaveMap.keys(places);
			if (known.equals(c.mapKnown) && c.mapZoom > 0) {
				zoom = c.mapZoom;
				cx = c.mapX;
				cz = c.mapZ;
			} else {
				fit();
				c.mapKnown = new ArrayList<>(known);
			}
		}
		clamp();
	}

	/** Zoom e centro perché la parte esplorata riempia la finestra, con meno nebbia possibile. */
	private void fit() {
		double[] box = CaveMap.explored();
		// spazio per le icone sul bordo
		int pad = 13;
		zoom = (float) Math.min((w - 2 * pad) / Math.max(1, box[2] - box[0]), (h - 2 * pad) / Math.max(1, box[3] - box[1]));
		zoom = Math.clamp(zoom, minZoom(), Math.max(minZoom(), MAX_FIT));
		double midX = (box[0] + box[2]) / 2;
		double midZ = (box[1] + box[3]) / 2;
		// lo spazio che avanza da una parte si sposta dove si vede di più
		double freeX = Math.max(0, (w - 2 * pad) / zoom - (box[2] - box[0])) / 2;
		double freeZ = Math.max(0, (h - 2 * pad) / zoom - (box[3] - box[1])) / 2;
		double best = -1;
		double bestX = midX;
		double bestZ = midZ;
		for (int i = -8; i <= 8; i++) {
			for (int j = -8; j <= 8; j++) {
				cx = midX + freeX * i / 8;
				cz = midZ + freeZ * j / 8;
				clamp();
				double rx = w / 2.0 / zoom;
				double rz = h / 2.0 / zoom;
				double score = CaveMap.seen(cx - rx, cz - rz, cx + rx, cz + rz) - 0.0005 * (Math.abs(i) + Math.abs(j));
				if (score > best) {
					best = score;
					bestX = cx;
					bestZ = cz;
				}
			}
		}
		cx = bestX;
		cz = bestZ;
	}

	private float minZoom() {
		return Math.min((float) w / CaveMap.W, (float) h / CaveMap.H);
	}

	/** Non si esce dalla mappa. */
	private void clamp() {
		zoom = Math.clamp(zoom, minZoom(), MAX_ZOOM);
		cx = clamp(cx, CaveMap.X0, CaveMap.W, w / 2.0 / zoom);
		cz = clamp(cz, CaveMap.Z0, CaveMap.H, h / 2.0 / zoom);
	}

	private static double clamp(double v, int from, int size, double half) {
		return half * 2 >= size ? from + size / 2.0 : Math.clamp(v, from + half, from + size - half);
	}

	/** Icone che si coprirebbero: si allontanano quanto basta. Dipende solo dallo zoom. */
	private void spread() {
		if (spread == zoom) {
			return;
		}
		spread = zoom;
		for (int i = 0; i < tiles.length; i++) {
			tiles[i][0] = (float) (places.get(i).x() * zoom);
			tiles[i][1] = (float) (places.get(i).z() * zoom);
		}
		for (int k = 0; k < 200; k++) {
			boolean again = false;
			for (int i = 0; i < tiles.length; i++) {
				for (int j = i + 1; j < tiles.length; j++) {
					float dx = tiles[j][0] - tiles[i][0];
					float dy = tiles[j][1] - tiles[i][1];
					float ox = APART - Math.abs(dx);
					float oy = APART - Math.abs(dy);
					if (ox <= 0.05f || oy <= 0.05f) {
						continue;
					}
					again = true;
					int axis = ox < oy ? 0 : 1;
					float push = (axis == 0 ? ox : oy) / 2 * ((axis == 0 ? dx : dy) < 0 ? -1 : 1);
					tiles[i][axis] -= push;
					tiles[j][axis] += push;
				}
			}
			if (!again) {
				return;
			}
		}
	}

	private int tileX(int i) {
		return (int) Math.round(x + w / 2.0 + tiles[i][0] - cx * zoom);
	}

	private int tileY(int i) {
		return (int) Math.round(y + h / 2.0 + tiles[i][1] - cz * zoom);
	}

	private int rows() {
		return Math.max(1, (h - LIST - 18) / ROW);
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private boolean onMap(double mx, double my) {
		return in(mx, my, x, y, w, h);
	}

	private CaveMap.Place at(double mx, double my) {
		if (onMap(mx, my)) {
			spread();
			for (int i = tiles.length - 1; i >= 0; i--) {
				if (in(mx, my, tileX(i) - 9, tileY(i) - 9, 18, 18)) {
					return places.get(i);
				}
			}
		} else if (in(mx, my, sideX + 1, y + LIST, sideW - 2, rows() * ROW)) {
			int i = (int) (my - y - LIST) / ROW + scroll;
			return i < places.size() ? places.get(i) : null;
		}
		return null;
	}

	// ------------------------------------------------------------------ disegno

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.fill(g, 0, 0, width, height, Anim.dim(this, BACK));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		Look.begin(1);
		hover = pan && moved ? null : at(mx, my);
		Look.fill(g, x - 3, y - 3, x + w + 3, y + h + 3, EDGE);
		g.enableScissor(x, y, x + w, y + h);
		CaveMap.draw(g, x, y, w, h, zoom, cx, cz);
		g.nextStratum();
		spread();
		int over = -1;
		for (int i = 0; i < tiles.length; i++) {
			if (places.get(i) == hover) {
				over = i;
			} else {
				tile(g, i, false);
			}
		}
		if (over >= 0) {
			g.nextStratum();
			tile(g, over, true);
		}
		g.nextStratum();
		CaveMap.mates((mateX, mateZ, color) -> CaveMap.dot(g, (int) Math.round(CaveMap.screenX(mateX, x, w, zoom, cx)), (int) Math.round(CaveMap.screenY(mateZ, y, h, zoom, cz)), color));
		g.nextStratum();
		player(g);
		g.disableScissor();
		g.nextStratum();
		side(g);
		if (hover != null && onMap(mx, my)) {
			tooltip(g, mx, my);
		}
		super.extractRenderState(g, mx, my, delta);
	}

	private void tile(GuiGraphicsExtractor g, int i, boolean over) {
		CaveMap.Place p = places.get(i);
		int tx = tileX(i);
		int ty = tileY(i);
		Look.fill(g, tx - 10, ty - 10, tx + 10, ty + 10, over ? WHITE : 0xFF000000);
		Look.fill(g, tx - 9, ty - 9, tx + 9, ty + 9, over ? WHITE : 0xFF000000 | p.color());
		Look.fill(g, tx - 8, ty - 8, tx + 8, ty + 8, TILE);
		g.item(PinData.item(p.icon()), tx - 8, ty - 8);
		if (tracked(p)) {
			g.nextStratum();
			mark(g, tx + 5, ty - 11);
		}
	}

	/** Rombo azzurro: il posto indicato dalla bussola. */
	private static void mark(GuiGraphicsExtractor g, int mx, int my) {
		for (int k = 0; k < 7; k++) {
			int half = 3 - Math.abs(3 - k);
			Look.fill(g, mx + 3 - half, my + k, mx + 4 + half, my + k + 1, 0xFF000000);
			if (half > 0) {
				Look.fill(g, mx + 4 - half, my + k, mx + 3 + half, my + k + 1, AQUA);
			}
		}
	}

	private static boolean tracked(CaveMap.Place p) {
		return Compass.shows(p.key());
	}

	/** Freccia rivolta dove guarda il giocatore. */
	private void player(GuiGraphicsExtractor g) {
		if (!CaveMap.here()) {
			return;
		}
		float part = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 at = minecraft.player.getPosition(part);
		g.pose().pushMatrix();
		g.pose().translate((float) CaveMap.screenX(at.x, x, w, zoom, cx), (float) CaveMap.screenY(at.z, y, h, zoom, cz));
		// 180 gradi = nord = in alto
		g.pose().rotate((float) Math.toRadians(minecraft.player.getViewYRot(part) + 180));
		arrow(g);
		g.pose().popMatrix();
	}

	/** Il giocatore, rivolto in alto, con il centro in (0, 0). */
	static void arrow(GuiGraphicsExtractor g) {
		arrow(g, new int[] {1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5}, -8, 5, 0xFF000000);
		g.nextStratum();
		arrow(g, new int[] {1, 1, 1, 2, 2, 3, 3, 4}, -6, 4, WHITE);
	}

	private static void arrow(GuiGraphicsExtractor g, int[] half, int top, int legs, int color) {
		for (int i = 0; i < half.length; i++) {
			Look.fill(g, -half[i], top + i, half[i], top + i + 1, color);
		}
		int low = top + half.length;
		Look.fill(g, -legs, low, -legs + 3, low + 1, color);
		Look.fill(g, legs - 3, low, legs, low + 1, color);
	}

	private void side(GuiGraphicsExtractor g) {
		int top = y - 3;
		int bottom = y + h + 3;
		Look.box(g, sideX, top, sideW, bottom - top, SIDE, EDGE);
		int right = sideX + sideW - 9;
		g.text(Look.font(), getTitle(), sideX + 9, y + 7, GOLD, true);
		String count = places.size() + "/" + CaveMap.total + " places";
		g.text(Look.font(), count, right - Look.font().width(count), y + 7, GRAY, true);
		Look.fill(g, sideX + 7, y + 20, right + 2, y + 21, EDGE);
		int shown = Math.min(rows(), places.size() - scroll);
		for (int k = 0; k < shown; k++) {
			CaveMap.Place p = places.get(k + scroll);
			int ry = y + LIST + k * ROW;
			if (p == hover) {
				Look.fill(g, sideX + 4, ry, sideX + sideW - 4, ry + ROW, 0xFF34343C);
			}
			Look.fill(g, sideX + 9, ry + 3, sideX + 16, ry + 10, 0xFF000000 | p.color());
			int end = right;
			if (CaveMap.here()) {
				String far = (int) Math.sqrt(minecraft.player.distanceToSqr(p.x(), p.y(), p.z())) + "m";
				end -= Look.font().width(far);
				g.text(Look.font(), far, end, ry + 3, DIM, true);
			}
			if (tracked(p)) {
				end -= 11;
				mark(g, end, ry + 3);
			}
			g.text(Look.font(), Look.font().plainSubstrByWidth(p.name(), end - sideX - 25), sideX + 22, ry + 3, WHITE, true);
		}
		if (places.size() > rows()) {
			// barra di scorrimento
			int size = rows() * ROW;
			int bar = Math.max(10, size * rows() / places.size());
			int by = y + LIST + (size - bar) * scroll / (places.size() - rows());
			Look.fill(g, sideX + sideW - 4, by, sideX + sideW - 2, by + bar, EDGE);
		}
		g.centeredText(Look.font(), "Scroll: zoom  Drag: move", sideX + sideW / 2, bottom - 14, 0xFF55555E);
	}

	private void tooltip(GuiGraphicsExtractor g, int mx, int my) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(hover.name()).withStyle(s -> s.withColor(hover.color())));
		lines.add(PinData.legacy("&eClick to travel!"));
		if (Config.get().compass != 2) {
			lines.add(PinData.legacy(tracked(hover) ? "&7Right-click: &bcompass off" : "&7Right-click: compass"));
		}
		g.setComponentTooltipForNextFrame(font, lines, mx, my);
	}

	// ------------------------------------------------------------------- mouse

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		CaveMap.Place p = at(event.x(), event.y());
		if (event.button() == 1) {
			if (p != null && Config.get().compass != 2) {
				click();
				send("mapnav " + p.key());
			}
			return true;
		}
		if (event.button() == 0) {
			pressed = p;
			pan = onMap(event.x(), event.y());
			moved = false;
			grab(event.x(), event.y());
		}
		return true;
	}

	private void grab(double mx, double my) {
		pressX = mx;
		pressY = my;
		fromX = cx;
		fromZ = cz;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (event.button() != 0 || !pan) {
			return true;
		}
		if (!moved && Math.hypot(event.x() - pressX, event.y() - pressY) > 3) {
			moved = true;
		}
		if (moved) {
			cx = fromX - (event.x() - pressX) / zoom;
			cz = fromZ - (event.y() - pressY) / zoom;
			clamp();
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() != 0) {
			return true;
		}
		CaveMap.Place p = pressed;
		boolean still = !moved;
		pressed = null;
		pan = false;
		moved = false;
		if (p != null && still && p == at(event.x(), event.y()) && !leaving) {
			leaving = true;
			click();
			// si chiude subito: se il viaggio è rifiutato, il motivo è in chat
			send("mapgo " + p.key());
			onClose();
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (onMap(mx, my)) {
			double wx = cx + (mx - x - w / 2.0) / zoom;
			double wz = cz + (my - y - h / 2.0) / zoom;
			zoom = Math.clamp(zoom * (float) Math.pow(1.2, sy), minZoom(), MAX_ZOOM);
			cx = wx - (mx - x - w / 2.0) / zoom;
			cz = wz - (my - y - h / 2.0) / zoom;
			clamp();
			if (pan) {
				grab(mx, my);
			}
		} else {
			scroll = Math.clamp(scroll - (int) Math.signum(sy), 0, Math.max(0, places.size() - rows()));
		}
		return true;
	}

	private void send(String what) {
		if (minecraft.getConnection() != null) {
			minecraft.getConnection().sendCommand("cavepin " + what);
		}
	}

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	@Override
	public void removed() {
		Config c = Config.get();
		c.mapZoom = zoom;
		c.mapX = cx;
		c.mapZ = cz;
		Config.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
