package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * Estrazione degli aspetti (qol_roll.sk). Il premio lo ha già deciso il server: qui
 * si vede solo l'animazione, scelta in Config.roll. Un clic salta alla fine.
 */
public final class RollScreen extends Screen {
	static final String[] STYLES = {"Case", "Slots", "Geode", "Off"};
	private static final int W = 330;
	private static final int H = 206;
	private static final int BG = 0xF0111217;
	private static final int GOLD = 0xFFD65A;
	private static final String[] RARITIES = {"common", "uncommon", "rare", "epic", "legendary"};
	private static final int[] COLORS = {0xD2D2DA, 0x55EB55, 0x5578FF, 0xC846F0, 0xFFAA00};
	/** Quanto spesso si vedono le rarità mentre gira. */
	private static final int[] OFTEN = {9, 6, 3, 2, 1};
	private static final int WIN = 44;
	private static final float CARD = 54;
	private static final float[] STOPS = {1.8f, 2.6f, 3.5f};
	private static final String[] ROCK = {"...kkkk...", "..kaabbk..", ".kaabbbck.", "kaabbbbbck", "kabbbbbcck", "kabbbbbcck", "kbbbbbccdk", ".kbbbccdk.", "..kcccdk..", "...kkkk..."};
	private static final int[][] CRACKS = {{4, 0}, {5, 1}, {4, 2}, {5, 3}, {4, 4}, {3, 4}, {5, 5}, {6, 5}, {4, 6}, {5, 7}, {2, 3}, {7, 4}, {3, 7}, {6, 8}, {4, 8}, {1, 4}, {8, 5}, {4, 9}};

	private record Prize(String key, ItemStack stack, int rarity, String name) {
		int color() {
			return COLORS[rarity];
		}
	}

	private final List<Prize> prizes = new ArrayList<>();
	private final int style;
	private final Random random = new Random();
	private final Prize[][] rows = new Prize[3][60];
	private final int seed = random.nextInt();
	/** Dove si ferma la linea dentro alla casella, prima di centrarsi. */
	private final float off = (random.nextFloat() - 0.5f) * 0.8f;
	private Prize win;
	private boolean fresh;
	private int dust;
	private int price;
	private String why = "";
	private long start = Util.getNanos();
	private boolean told;
	private boolean leaving;
	private int heard = -1;
	private int x;
	private int y;
	private int cx;
	private int cy;

	private RollScreen(int style) {
		super(Component.literal("Cosmetic Draw"));
		this.style = style;
	}

	/** Riga "roll" del server. */
	static void handle(String line) {
		String[] parts = line.split(" ;; ");
		String[] head = parts[0].split(" ");
		RollScreen s = new RollScreen(Math.min(Config.get().roll, 2));
		for (int i = 1; i < parts.length; i++) {
			String[] p = parts[i].split("\\|");
			int rarity = Math.max(0, List.of(RARITIES).indexOf(p[2]));
			ItemStack stack = PinData.model(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(p[1])), "cos_" + p[0]);
			Prize prize = new Prize(p[0], stack, rarity, p[3]);
			s.prizes.add(prize);
			if (p[0].equals(head[0])) {
				s.win = prize;
			}
		}
		if (s.win == null) {
			return;
		}
		s.fresh = head[1].equals("1");
		s.dust = Integer.parseInt(head[2]);
		s.price = Integer.parseInt(head[3]);
		s.why = head[4].equals("ok") ? "" : head[4].replace('_', ' ');
		for (Prize[] row : s.rows) {
			for (int i = 0; i < row.length; i++) {
				row[i] = s.any();
			}
			row[WIN] = s.win;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof RollScreen old) {
			old.leaving = true;
		}
		mc.gui.setScreen(s);
	}

	private Prize any() {
		int total = prizes.stream().mapToInt(p -> OFTEN[p.rarity]).sum();
		int k = random.nextInt(total);
		for (Prize p : prizes) {
			k -= OFTEN[p.rarity];
			if (k < 0) {
				return p;
			}
		}
		return win;
	}

	private float seconds() {
		return (Util.getNanos() - start) / 1e9f;
	}

	/** Quando si vede il premio. */
	private float end() {
		return style == 0 ? 5.2f : style == 1 ? STOPS[2] + 0.15f : 3f;
	}

	private static float ease(float t, float power) {
		return 1 - (float) Math.pow(1 - Math.clamp(t, 0f, 1f), power);
	}

	private static int mix(int a, int b, float t) {
		return MobSpawn.mix(a, b, Math.clamp(t, 0f, 1f));
	}

	private static int alpha(int color, float a) {
		return (int) (255 * Math.clamp(a, 0f, 1f)) << 24 | color & 0xFFFFFF;
	}

	private void sound(SoundEvent sound, float pitch, float volume) {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
	}

	private void send(String what) {
		if (minecraft.getConnection() != null) {
			minecraft.getConnection().sendCommand("cavepin " + what);
		}
	}

	/** Messaggio in chat e suono li dà il server, solo a animazione finita. */
	private void tell() {
		if (!told) {
			told = true;
			send("rolled");
		}
	}

	// ----------------------------------------------------------------- disegno

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.fill(g, 0, 0, width, height, 0x96000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		Look.begin(1);
		x = (width - W) / 2;
		y = (height - H) / 2;
		cx = x + W / 2;
		cy = y + (style == 1 ? 82 : 88);
		float t = seconds();
		float u = t - end();
		boolean done = u >= 0;
		if (done) {
			tell();
		}
		Look.box(g, x, y, W, H, BG, done ? alpha(win.color(), 1) : 0xFF5C5C68);
		g.enableScissor(x + 1, y + 1, x + W - 1, y + H - 1);
		if (done) {
			if (style == 2) {
				rays(g, u);
			}
			texture(g, "glow", cx, cy, 115, alpha(win.color(), 0.6f * Math.min(1, u * 4)));
		}
		switch (style) {
			case 0 -> strip(g, t, done);
			case 1 -> slots(g, t, u, done);
			default -> geode(g, t, u, done);
		}
		if (done && fresh) {
			sparks(g, u);
		}
		g.nextStratum();
		if (done) {
			float a = Math.min(1, 0.05f + u * 3);
			g.centeredText(Look.font(), fresh ? "NEW!" : "Already unlocked", cx, y + 9, alpha(fresh ? win.color() : 0xA0A0A8, a));
			big(g, win.name, cx, y + 147, alpha(win.color(), a));
			g.centeredText(Look.font(), Component.literal(RARITIES[win.rarity].toUpperCase()).withStyle(net.minecraft.ChatFormatting.BOLD), cx, y + 162, alpha(win.color(), a));
		} else {
			g.centeredText(Look.font(), "Drawing...", cx, y + 9, 0xFFEBEBF0);
			g.centeredText(Look.font(), "Click to skip", cx, y + 158, 0xFF6E6E78);
		}
		g.disableScissor();
		g.nextStratum();
		g.text(Look.font(), dust + " Trophy Dust", x + 10, y + H - 17, 0xFFFFD65A, true);
		button(g, "Back", x + W - 58, 50, true, mx, my);
		button(g, "Draw Again (" + price + ")", x + W - 160, 96, done && why.isEmpty(), mx, my);
		if (done && !why.isEmpty()) {
			g.centeredText(Look.font(), why, cx, y + 173, 0xFFFF7878);
		}
	}

	private void button(GuiGraphicsExtractor g, String text, int bx, int bw, boolean active, int mx, int my) {
		int by = y + H - 22;
		boolean over = active && mx >= bx && mx < bx + bw && my >= by && my < by + 16;
		if (Look.classic()) {
			g.fill(bx, by, bx + bw, by + 16, over ? 0xFF3C3C45 : 0xFF26262C);
			g.outline(bx, by, bw, 16, over ? 0xFFB4B4BE : 0xFF5C5C68);
		} else if (active && !text.equals("Back")) {
			Look.primary(g, bx, by, bw, 16, over);
		} else {
			Look.button(g, bx, by, bw, 16, over);
		}
		g.centeredText(Look.font(), text, bx + bw / 2, by + 4, active ? 0xFFFFFFFF : 0xFF6E6E78);
	}

	private void big(GuiGraphicsExtractor g, String text, int bx, int by, int color) {
		g.pose().pushMatrix();
		g.pose().translate(bx, by);
		g.pose().scale(1.5f, 1.5f);
		g.centeredText(Look.font(), text, 0, 0, color);
		g.pose().popMatrix();
	}

	private static void texture(GuiGraphicsExtractor g, String name, float tx, float ty, float r, int color) {
		int size = name.equals("glow") ? 128 : 256;
		g.pose().pushMatrix();
		g.pose().translate(tx, ty);
		g.pose().scale(r * 2 / size, r * 2 / size);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/roll/" + name + ".png"), -size / 2, -size / 2, 0, 0, size, size, size, size, color);
		g.pose().popMatrix();
	}

	/** Icona di lato size, centrata; dim la scurisce. */
	private static void icon(GuiGraphicsExtractor g, Prize p, float ix, float iy, float size) {
		g.pose().pushMatrix();
		g.pose().translate(ix, iy);
		g.pose().scale(size / 16, size / 16);
		g.item(p.stack, -8, -8);
		g.pose().popMatrix();
	}

	/** Cassa: la striscia rallenta sotto alla linea. */
	private void strip(GuiGraphicsExtractor g, float t, boolean done) {
		float roll = end() - 0.45f;
		float to = WIN + off;
		float pos = 3 + (to - 3) * ease(t / roll, 3.6f);
		if (t > roll) {
			pos = to - off * ease((t - roll) / 0.35f, 2);
		}
		int passed = (int) (pos + 0.5f);
		if (passed != heard && !done) {
			heard = passed;
			sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.12f);
		}
		for (int i = 0; i < 60; i++) {
			float dx = (i - pos) * CARD;
			if (Math.abs(dx) > W / 2f + CARD) {
				continue;
			}
			Prize p = rows[0][i];
			boolean mine = done && i == WIN;
			int z = mine ? 29 : 25;
			g.pose().pushMatrix();
			g.pose().translate(cx + dx, cy);
			int base = 0xFF000000 | mix(0x24262D, p.color(), 0.1f);
			g.fillGradient(-z, -z, z, z, base, 0xFF000000 | mix(0x24262D, p.color(), 0.45f));
			Look.fill(g, -z, z - 3, z, z, 0xFF000000 | p.color());
			g.pose().popMatrix();
			icon(g, p, cx + dx, cy - 2, mine ? 42 : 34);
		}
		g.nextStratum();
		if (done) {
			Look.fill(g, x + 1, cy - 26, cx - 29, cy + 26, 0xB4111217);
			Look.fill(g, cx + 29, cy - 26, x + W - 1, cy + 26, 0xB4111217);
		}
		for (int i = 0; i < 40; i++) {
			int fade = alpha(BG, 1 - i / 40f);
			Look.fill(g, x + 1 + i, cy - 30, x + 2 + i, cy + 30, fade);
			Look.fill(g, x + W - 2 - i, cy - 30, x + W - 1 - i, cy + 30, fade);
		}
		if (!done) {
			Look.fill(g, cx - 1, cy - 34, cx + 1, cy + 34, 0xFF000000 | GOLD);
			for (int i = 0; i < 5; i++) {
				Look.fill(g, cx - 5 + i, cy - 38 + i, cx + 5 - i, cy - 37 + i, 0xFF000000 | GOLD);
				Look.fill(g, cx - 5 + i, cy + 37 - i, cx + 5 - i, cy + 38 - i, 0xFF000000 | GOLD);
			}
		}
	}

	/** Slot: tre rulli che si fermano uno alla volta. */
	private void slots(GuiGraphicsExtractor g, float t, float u, boolean done) {
		boolean lit = done && (u > 1.6f || (int) (u * 8) % 2 == 0);
		Look.fill(g, cx - 94, cy - 57, cx + 94, cy + 57, 0xFF5C421E);
		Look.fill(g, cx - 91, cy - 54, cx + 91, cy + 54, lit ? 0xFFFFDC6E : 0xFF967034);
		Look.fill(g, cx - 87, cy - 50, cx + 87, cy + 50, 0xFF281E12);
		for (int q = 0; q < 3; q++) {
			int left = cx - 85 + q * 58;
			Look.fill(g, left, cy - 48, left + 54, cy + 48, 0xFF1A1C22);
			float pos = t < STOPS[q] ? WIN * ease(t / STOPS[q], 2.4f) : WIN + 0.16f * (float) Math.sin(Math.min(1, (t - STOPS[q]) / 0.25f) * Math.PI);
			if (t >= STOPS[q] && heard < q) {
				heard = q;
				sound(SoundEvents.IRON_DOOR_CLOSE, 1.3f + q * 0.15f, 0.35f);
			}
			g.enableScissor(left, cy - 48, left + 54, cy + 48);
			for (int i = 0; i < 60; i++) {
				float dy = (pos - i) * 42;
				if (Math.abs(dy) < 72) {
					icon(g, rows[q][i], left + 27, cy + dy, 34);
				}
			}
			g.disableScissor();
		}
		g.nextStratum();
		int shade = done ? 0xC8 : 0xA0;
		for (int i = 0; i < 26; i++) {
			int c = (done ? shade : shade * (26 - i) / 26) << 24 | 0x0A0A0D;
			Look.fill(g, cx - 85, cy - 48 + i, cx + 85, cy - 47 + i, c);
			Look.fill(g, cx - 85, cy + 47 - i, cx + 85, cy + 48 - i, c);
		}
		int line = 0xFF000000 | (done ? win.color() : GOLD);
		Look.outline(g, cx - 91, cy - 21, 182, 42, line);
	}

	/** Geode: trema, si crepa con il colore della rarità e si spacca. */
	private void geode(GuiGraphicsExtractor g, float t, float u, boolean done) {
		if (!done) {
			int n = Math.min(3, (int) (t / end() * 4));
			float loc = t / end() * 4 % 1;
			if (n != heard) {
				heard = n;
				if (n > 0) {
					sound(SoundEvents.AMETHYST_BLOCK_BREAK, 0.7f + n * 0.15f, 0.7f);
					sound(SoundEvents.STONE_BREAK, 0.6f + n * 0.1f, 0.6f);
				}
			}
			float open = new float[] {0, 0.25f, 0.55f, 1}[n];
			// il colore sale fino alla rarità del premio
			int color = n == 0 ? COLORS[0] : COLORS[Math.min(win.rarity, n == 1 ? 1 : n == 2 ? 3 : 4)];
			float shake = n > 0 && loc < 0.6f ? (float) Math.sin(t * 60) * 4 * (0.6f - loc) / 0.6f : 0;
			texture(g, "glow", cx, cy, 55 + 50 * open, alpha(color, 0.25f + 0.5f * open));
			g.pose().pushMatrix();
			g.pose().translate(cx + shake, cy);
			for (int r = 0; r < 10; r++) {
				for (int c = 0; c < 10; c++) {
					int rock = switch (ROCK[r].charAt(c)) {
						case 'k' -> 0x1E1E24;
						case 'a' -> 0x9696A0;
						case 'b' -> 0x6E6E78;
						case 'c' -> 0x54545E;
						case 'd' -> 0x3E3E48;
						default -> -1;
					};
					if (rock < 0) {
						continue;
					}
					for (int k = 0; k < (int) (CRACKS.length * open); k++) {
						if (CRACKS[k][0] == c && CRACKS[k][1] == r) {
							rock = mix(color, 0xFFFFFF, 0.5f);
						}
					}
					Look.fill(g, c * 8 - 40, r * 8 - 40, c * 8 - 32, r * 8 - 32, 0xFF000000 | rock);
				}
			}
			g.pose().popMatrix();
			return;
		}
		if (heard < 9) {
			heard = 9;
			sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 1);
		}
		Random r = new Random(seed);
		for (int i = 0; i < 40; i++) {
			double a = r.nextDouble() * Math.PI * 2;
			float d = 150 * ease(u / 1.1f, 2) * (0.4f + 0.6f * r.nextFloat());
			float size = 8 * (1 - u / 1.1f) * (0.5f + r.nextFloat());
			if (size > 0.4f) {
				square(g, cx + (float) Math.cos(a) * d, cy + (float) Math.sin(a) * d + 80 * u * u, size, 0xFF000000 | (i % 4 == 3 ? win.color() : i % 4 == 0 ? 0x6E6E78 : i % 4 == 1 ? 0x54545E : 0x9696A0));
			}
		}
		float pop = ease(u * 2.5f, 3) + 0.15f * (float) Math.sin(Math.min(1, u * 2.5f) * Math.PI);
		icon(g, win, cx, cy + 2 * (float) Math.sin(u * 2.5f), 16 + 44 * pop);
		if (u < 0.25f) {
			g.nextStratum();
			Look.fill(g, x + 1, y + 1, x + W - 1, y + H - 1, alpha(0xFFFFFF, 0.85f * (1 - u * 4)));
		}
	}

	private void rays(GuiGraphicsExtractor g, float u) {
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(u * 0.35f);
		texture(g, "rays", 0, 0, 190, alpha(win.color(), 0.35f * Math.min(1, u * 3)));
		g.pose().popMatrix();
	}

	private void sparks(GuiGraphicsExtractor g, float u) {
		if (u > 1.5f) {
			return;
		}
		g.nextStratum();
		float v = u / 1.5f;
		Random r = new Random(seed + 1);
		for (int i = 0; i < 30 + 20 * win.rarity; i++) {
			double a = r.nextDouble() * Math.PI * 2;
			float d = 135 * (0.3f + 0.7f * r.nextFloat()) * ease(v, 2);
			float size = 3.4f * (1 - v) * (0.5f + r.nextFloat());
			square(g, cx + (float) Math.cos(a) * d, cy + (float) Math.sin(a) * d * 0.7f + 55 * v * v, size, 0xFF000000 | (i % 3 == 0 ? 0xFFFFFF : win.color()));
		}
	}

	private static void square(GuiGraphicsExtractor g, float sx, float sy, float size, int color) {
		g.pose().pushMatrix();
		g.pose().translate(sx, sy);
		g.pose().scale(size, size);
		g.pose().translate(-0.5f, -0.5f);
		Look.fill(g, 0, 0, 1, 1, color);
		g.pose().popMatrix();
	}

	// ------------------------------------------------------------------- mouse

	private boolean over(MouseButtonEvent e, int bx, int bw) {
		return e.x() >= bx && e.x() < bx + bw && e.y() >= y + H - 22 && e.y() < y + H - 6;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (leaving) {
			return true;
		}
		if (over(event, x + W - 58, 50)) {
			// "cosmetics" dà anche il risultato, se manca
			leaving = true;
			told = true;
			sound(SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.25f);
			send("cosmetics");
		} else if (seconds() < end()) {
			start = Util.getNanos() - (long) (end() * 1e9);
			heard = style == 1 ? 3 : heard;
		} else if (why.isEmpty() && over(event, x + W - 160, 96)) {
			leaving = true;
			sound(SoundEvents.UI_BUTTON_CLICK.value(), 1, 0.25f);
			send("draw");
		}
		return true;
	}

	@Override
	public void onClose() {
		tell();
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
