package caveqol.client;

import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;

/**
 * Tutorial: lo schermo si scurisce e resta illuminato il riquadro vero di cui si parla, uno alla volta. Parte dopo la
 * scelta del primo avvio (LayoutScreen), poi da Settings ➜ General o con /caveqol tutorial. I riquadri ancora vuoti
 * mostrano il loro esempio; per quelli spenti, e per quello che non è un riquadro, c'è una piccola scena.
 */
public final class TutorialScreen extends Screen {
	/** id = cosa illuminare e quale scena disegnare. */
	private record Step(String id, String title, String text, String key) {
	}

	private static final int W = 212;
	private static final int SCENE = 68;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFB4B4BE;
	private static final int FAINT = 0xFF8C8C96;
	private static final int GOLD = 0xFFFFC83C;

	private final Screen parent;
	private final List<Step> steps;
	private int page;
	/** Il buco nello scuro: x0, y0, x1, y1; scivola da un riquadro all'altro. */
	private float[] hole;
	private long last;
	private final long start = System.nanoTime();
	/** Il fumetto com'è stato disegnato l'ultima volta. */
	private int bx;
	private int by;
	private int bh;

	TutorialScreen(Screen parent) {
		super(Component.literal("Mod Tutorial"));
		this.parent = parent;
		List<Step> all = new java.util.ArrayList<>(List.of(
				new Step("panels", "Your Panels", "They show what matters while you play, and hide when they are empty. Open the chat and click one to open its menu.", name(Minecraft.getInstance().options.keyChat, "")),
				new Step("move", "Move Them", "Drag a panel anywhere. Drop it next to another one to join them. The wheel changes the size.", name(CaveQol.moveKey(), "/caveqol move")),
				new Step("map", "Map and Compass", "Click the map to travel. Right-click a place and the compass shows you the way.", ""),
				new Step("pin", "Pin a Recipe", "Pin it in /recipes or in JEI. The panel shows what you still need: click an item to see how to make it.", "")));
		if (Config.get().itemLock && !ItemLock.key().isUnbound()) {
			all.add(new Step("lock", "Lock an Item", "Point at an item in your inventory and press the key. You can't drop, trade or trash it by mistake.", name(ItemLock.key(), "")));
		}
		all.add(new Step("settings", "Change Anything", "All the settings of the mod are here. You can also start this tutorial again.", CaveQol.settingsKey()));
		steps = List.copyOf(all);
	}

	private static String name(KeyMapping key, String unbound) {
		return key.isUnbound() ? unbound : key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
	}

	// ------------------------------------------------------------- posizioni

	/** Il riquadro di cui parla il passo; null = non si vede, e al suo posto c'è la scena. */
	private static Panel target(String id) {
		List<Panel> wanted = switch (id) {
			case "panels" -> List.of(Panel.COMMISSIONS, Panel.TIMERS, Panel.MINING, Panel.OBJECTIVES);
			case "move" -> List.of(Panel.MINING, Panel.BOARD, Panel.COMMISSIONS, Panel.TIMERS);
			case "map" -> List.of(Panel.MAP);
			case "pin" -> List.of(Panel.PIN);
			default -> List.of();
		};
		for (Panel p : wanted) {
			if (Dock.of(p) != null) {
				return p;
			}
		}
		return null;
	}

	/** Dove sta sullo schermo: il riquadro, o tutto il suo gruppo. */
	private static float[] place(Panel p, boolean all) {
		Dock.Group group = Dock.of(p);
		float s = group.s;
		if (all) {
			return new float[] {group.x, group.y, group.x + group.w * s, group.y + group.h * s};
		}
		float x = group.x + group.left(p) * s;
		float y = group.y + group.top(p) * s;
		return new float[] {x, y, x + group.colW[group.column(p)] * s, y + p.h * s};
	}

	private static boolean in(double mx, double my, double x, double y, double w, double h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private int footY() {
		return by + bh - 24;
	}

	private int nextX() {
		return bx + W - 62;
	}

	private int skipX() {
		return nextX() - 12 - Look.font().width("Skip");
	}

	private int backX() {
		return skipX() - 12 - Look.font().width("Back");
	}

	private boolean overText(double mx, double my, int x, String text) {
		return in(mx, my, x - 4, footY(), Look.font().width(text) + 8, 16);
	}

	// --------------------------------------------------------------- disegno

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		Look.begin(1);
		Dock.draw(g, false);
		g.nextStratum();
		Step step = steps.get(page);
		Panel p = target(step.id());
		boolean scene = p == null;
		int lines = Look.font().split(Component.literal(step.text()), W - 20).size();
		bh = 54 + lines * 9 + (scene ? SCENE + 6 : 0);
		bx = (width - W) / 2;
		by = (height - bh) / 2;
		// 1 = il fumetto è a destra del riquadro, -1 = a sinistra, 0 = al centro senza freccia
		int side = 0;
		float[] to = scene ? new float[] {bx, by, bx + W, by + bh} : place(p, step.id().equals("move"));
		if (!scene) {
			side = to[2] + 22 + W <= width ? 1 : to[0] - 22 - W >= 0 ? -1 : 0;
			bx = side == 1 ? Math.round(to[2]) + 16 : side == -1 ? Math.round(to[0]) - 16 - W : bx;
			by = side == 0 ? by : Math.clamp(Math.round((to[1] + to[3]) / 2 - bh / 2f), 6, Math.max(6, height - bh - 6));
		}
		glide(to);
		int x0 = Math.round(hole[0]);
		int y0 = Math.round(hole[1]);
		int x1 = Math.round(hole[2]);
		int y1 = Math.round(hole[3]);
		int dim = Anim.dim(this, 0xA8000000);
		g.fill(0, 0, width, y0, dim);
		g.fill(0, y1, width, height, dim);
		g.fill(0, y0, x0, y1, dim);
		g.fill(x1, y0, width, y1, dim);
		if (!scene) {
			int grow = Math.round(1.5f + 1.5f * (float) Math.sin(time() * 4));
			Look.outline(g, x0 - grow, y0 - grow, x1 - x0 + grow * 2, y1 - y0 + grow * 2, GOLD);
		}
		g.nextStratum();
		if (side != 0) {
			int ay = Math.clamp(Math.round((to[1] + to[3]) / 2), by + 12, by + bh - 12);
			for (int i = 0; i < 7; i++) {
				int ax = side == 1 ? bx - 7 + i : bx + W + 6 - i;
				g.fill(ax, ay - i, ax + 1, ay + i + 1, GOLD);
			}
		}
		Look.box(g, bx, by, W, bh, 0xFF1A1A1E, GOLD);
		g.text(Look.font(), Component.literal(step.title()).withStyle(Look::title), bx + 10, by + 10, WHITE, false);
		if (!step.key().isEmpty()) {
			key(g, step.key(), bx + W - 19 - Look.font().width(step.key()), by + 6, false);
		}
		int ty = by + 26;
		if (scene) {
			Look.fill(g, bx + 10, ty, bx + W - 10, ty + SCENE, 0xFF101014);
			scene(g, step.id(), bx + 10, ty, W - 20, SCENE);
			g.nextStratum();
			ty += SCENE + 6;
		}
		g.textWithWordWrap(Look.font(), Component.literal(step.text()), bx + 10, ty, W - 20, SUB);
		foot(g, mx, my);
		super.extractRenderState(g, mx, my, delta);
	}

	private void glide(float[] to) {
		long now = System.nanoTime();
		float keep = hole == null || !Config.get().animations ? 0 : (float) Math.exp(-Math.min(100, (now - last) / 1e6f) / 55);
		last = now;
		float[] from = hole == null ? to : hole;
		hole = new float[4];
		for (int i = 0; i < 4; i++) {
			hole[i] = to[i] + (from[i] - to[i]) * keep;
		}
	}

	private void foot(GuiGraphicsExtractor g, int mx, int my) {
		int y = footY();
		for (int i = 0; i < steps.size(); i++) {
			Look.fill(g, bx + 11 + i * 8, y + 6, bx + 15 + i * 8, y + 10, i == page ? GOLD : i < page ? 0xFF8A7434 : 0xFF50505A);
		}
		if (page > 0) {
			g.text(Look.font(), "Back", backX(), y + 4, overText(mx, my, backX(), "Back") ? WHITE : FAINT, false);
		}
		boolean done = page == steps.size() - 1;
		if (!done) {
			g.text(Look.font(), "Skip", skipX(), y + 4, overText(mx, my, skipX(), "Skip") ? WHITE : FAINT, false);
		}
		Look.primary(g, nextX(), y, 52, 16, in(mx, my, nextX(), y, 52, 16));
		g.centeredText(Look.font(), done ? "Done" : "Next", nextX() + 26, y + 4, WHITE);
	}

	/** Un tasto della tastiera, alto 15. */
	private static void key(GuiGraphicsExtractor g, String key, int x, int y, boolean down) {
		int w = Look.font().width(key) + 9;
		Look.button(g, x, y + (down ? 1 : 0), w, 15, down);
		g.centeredText(Look.font(), key, x + w / 2 + 1, y + 4 + (down ? 1 : 0), GOLD);
	}

	// ----------------------------------------------------------------- scene

	private float time() {
		return (System.nanoTime() - start) / 1e9f;
	}

	private void scene(GuiGraphicsExtractor g, String id, int x, int y, int w, int h) {
		float u = time() % 3.6f;
		int cx = x + w / 2;
		int cy = y + h / 2;
		switch (id) {
			case "panels" -> Dock.sample(g, Panel.COMMISSIONS, x + 6, y + 4, w - 12, h - 8, false);
			case "move" -> Dock.example(g, x, y, w, h, 16);
			case "map" -> {
				// fuori dalla caverna la minimappa non c'è
				if (!Dock.sample(g, Panel.MAP, x + 6, y + 4, w - 12, h - 8, false)) {
					g.pose().pushMatrix();
					g.pose().translate(cx - 16, cy - 16);
					g.pose().scale(2, 2);
					g.item(PinData.model(Items.COMPASS, "guide_menu"), 0, 0);
					g.pose().popMatrix();
				}
			}
			case "pin" -> Dock.sample(g, Panel.PIN, x + 6, y + 4, w - 12, h - 8, false);
			case "lock" -> {
				int left = cx - 58;
				for (int i = 0; i < 5; i++) {
					int sx = left + i * 18;
					g.fill(sx, cy - 9, sx + 18, cy + 9, 0xFF3A3A44);
					g.fill(sx + 1, cy - 8, sx + 17, cy + 8, i == 2 ? 0xFF55555F : 0xFF25252B);
				}
				g.item(PinData.model(Items.STONE_PICKAXE, "coal_pickaxe"), left + 1, cy - 8);
				g.item(PinData.model(Items.IRON_PICKAXE, "iron_pickaxe"), left + 37, cy - 8);
				g.item(PinData.model(Items.COAL, "coal"), left + 73, cy - 8);
				g.nextStratum();
				if (u > 1.5f) {
					g.fill(left + 37, cy - 8, left + 41, cy - 4, 0xFF000000);
					g.fill(left + 38, cy - 7, left + 40, cy - 5, WHITE);
				}
				key(g, steps.get(page).key(), left + 104, cy - 8, u > 1.35f && u < 1.65f);
				cursor(g, left + 46, cy + 2, false);
			}
			default -> {
				String[] rows = {"Minimap", "Health Bars"};
				for (int i = 0; i < 2; i++) {
					int ry = cy - 22 + i * 24;
					Look.row(g, cx - 75, ry, 150, 20, 0xFF25252B);
					g.text(Look.font(), rows[i], cx - 67, ry + 6, WHITE, false);
					Look.toggle(g, cx + 68, ry, 20, i == 0 || u > 1.4f);
				}
				g.nextStratum();
				float k = Math.clamp((u - 0.3f) / 0.9f, 0f, 1f);
				k = k * k * (3 - 2 * k);
				cursor(g, cx + 14 + k * 42, cy - 8 + k * 19, u > 1.3f && u < 1.55f);
			}
		}
	}

	private static void cursor(GuiGraphicsExtractor g, float x, float y, boolean down) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		for (int i = -1; i < 10; i++) {
			int w = i < 6 ? i + 1 : 10 - i;
			g.fill(-1, i, Math.max(w, 0) + 1, i + 1, 0xFF000000);
			if (i >= 0 && i < 9) {
				g.fill(0, i, w, i + 1, down ? GOLD : WHITE);
			}
		}
		g.pose().popMatrix();
	}

	// ----------------------------------------------------------------- mouse

	private void go(int to) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
		if (to >= steps.size()) {
			onClose();
		} else {
			page = Math.max(0, to);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x();
		double my = event.y();
		if (event.button() != 0) {
			return true;
		}
		if (in(mx, my, nextX(), footY(), 52, 16)) {
			go(page + 1);
		} else if (page > 0 && overText(mx, my, backX(), "Back")) {
			go(page - 1);
		} else if (page < steps.size() - 1 && overText(mx, my, skipX(), "Skip")) {
			go(steps.size());
		} else if (hole != null && !in(mx, my, bx, by, W, bh) && in(mx, my, hole[0], hole[1], hole[2] - hole[0], hole[3] - hole[1])) {
			// chi clicca il riquadro illuminato va avanti
			go(page + 1);
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		switch (event.key()) {
			case InputConstants.KEY_RIGHT, InputConstants.KEY_RETURN, InputConstants.KEY_SPACE -> go(page + 1);
			case InputConstants.KEY_LEFT, InputConstants.KEY_BACKSPACE -> go(page - 1);
			default -> {
				return super.keyPressed(event);
			}
		}
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
