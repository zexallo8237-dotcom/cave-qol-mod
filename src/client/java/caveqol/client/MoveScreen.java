package caveqol.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Schermo vuoto per spostare i riquadri: niente barra della vita, chat o menu
 * (HudMixin). I riquadri accesi che adesso sono vuoti si vedono in grigio. La
 * barra dei pulsanti si toglie da sola dai piedi: mai un riquadro sotto. Un clic
 * su un riquadro apre la finestrella del suo anchor (AnchorWindow).
 */
public class MoveScreen extends Screen {
	private static final int W = 272;
	private static final int H = 26;
	private static final int BW = 58;
	private static final String[] BUTTONS = {"Reset All", "Settings", "Done"};

	private final Screen parent;
	private int x;
	private int y;
	/** Primo clic su Reset All: il secondo, entro 3 secondi, lo fa davvero. */
	private long sure;
	private AnchorWindow window;

	public MoveScreen(Screen parent) {
		super(Component.literal("Move Panels"));
		this.parent = parent;
	}

	/** La barra copre questo punto. */
	boolean covers(double mx, double my) {
		return mx >= x && my >= y && mx < x + W && my < y + H || window != null && window.covers(mx, my);
	}

	/** Clic su un riquadro senza trascinarlo. */
	void select(Panel panel) {
		if (window != null) {
			window.apply();
		}
		window = new AnchorWindow(panel);
	}

	/** Finito di trascinare: con la finestrella aperta passa a quel riquadro. */
	void dropped(Panel panel) {
		if (window != null) {
			window = new AnchorWindow(panel);
		}
	}

	/** Al centro in basso o in alto; se c'è un riquadro, il posto libero più in basso. */
	private void placeBar() {
		int[] columns = {(width - W) / 2, 6, width - W - 6};
		for (int at : new int[] {height - H - 6, 6}) {
			if (bar(columns[0], at)) {
				return;
			}
		}
		for (int at = height - H - 6; at >= 6; at -= 4) {
			for (int column : columns) {
				if (bar(column, at)) {
					return;
				}
			}
		}
		x = columns[0];
		y = height - H - 6;
	}

	private boolean bar(int x, int y) {
		if (!Dock.empty(x - 4, y - 4, W + 8, H + 8) || window != null && window.touches(x - 4, y - 4, W + 8, H + 8)) {
			return false;
		}
		this.x = x;
		this.y = y;
		return true;
	}

	private int buttonX(int i) {
		return x + W - (BUTTONS.length - i) * (BW + 4);
	}

	private int buttonAt(double mx, double my) {
		for (int i = 0; i < BUTTONS.length; i++) {
			if (mx >= buttonX(i) && mx < buttonX(i) + BW && my >= y + 5 && my < y + 21) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// il mondo si vede, appena più scuro
		Look.fill(g, 0, 0, width, height, 0x60000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Look.begin(1);
		Dock.draw(g, true);
		if (window == null || Dock.dragging()) {
			Dock.outline(g, Look.font());
		}
		if (window != null && window.group() == null) {
			window = null;
		}
		if (window != null) {
			window.lines(g, Look.font(), width, height);
		}
		if (Dock.dragging()) {
			// mentre si trascina tutto lo schermo è libero
			return;
		}
		if (window != null) {
			window.draw(g, Look.font(), mouseX, mouseY, width, height);
		}
		placeBar();
		g.nextStratum();
		Look.box(g, x, y, W, H, 0xFF1A1A1E, 0xFF4E4E58);
		g.text(Look.font(), "Drag: move", x + 7, y + 4, 0xFFA5A5AF, true);
		g.text(Look.font(), "Click: anchor", x + 7, y + 14, 0xFFA5A5AF, true);
		boolean ask = System.currentTimeMillis() < sure;
		for (int i = 0; i < BUTTONS.length; i++) {
			SettingsScreen.box(g, buttonX(i), y + 5, BW, 16, buttonAt(mouseX, mouseY) == i);
			g.centeredText(Look.font(), i == 0 && ask ? "Sure?" : BUTTONS[i], buttonX(i) + BW / 2, y + 9, i == 0 && ask ? 0xFFFF5555 : 0xFFFFFFFF);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		int i = event.button() == 0 ? buttonAt(event.x(), event.y()) : -1;
		if (i < 0 && window != null) {
			boolean on = window.covers(event.x(), event.y());
			if (on && event.button() == 0) {
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
			}
			if (!on || event.button() == 0 && !window.click(event.x(), event.y(), event.hasShiftDown())) {
				window.apply();
				window = null;
			}
			return true;
		}
		if (i < 0) {
			return super.mouseClicked(event, doubled);
		}
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
		if (i == 0) {
			if (System.currentTimeMillis() < sure) {
				sure = 0;
				Config.get().resetPositions();
				Config.save();
			} else {
				sure = System.currentTimeMillis() + 3000;
			}
		} else if (i == 1) {
			minecraft.gui.setScreen(new SettingsScreen(parent));
		} else {
			onClose();
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (window != null && window.covers(mx, my)) {
			window.scroll(mx, my, dy, minecraft.hasShiftDown());
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (window != null && window.key(event.key())) {
			return true;
		}
		if (CaveQol.move != null && CaveQol.move.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}

	@Override
	public void removed() {
		if (window != null) {
			window.apply();
		}
		Config.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
