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
 * barra dei pulsanti si toglie da sola dai piedi: mai un riquadro sotto.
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

	public MoveScreen(Screen parent) {
		super(Component.literal("Move Panels"));
		this.parent = parent;
	}

	/** La barra copre questo punto. */
	boolean covers(double mx, double my) {
		return mx >= x && my >= y && mx < x + W && my < y + H;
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
		if (!Dock.empty(x - 4, y - 4, W + 8, H + 8)) {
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
		g.fill(0, 0, width, height, 0x60000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Dock.draw(g, true);
		Dock.outline(g, font);
		if (Dock.dragging()) {
			// mentre si trascina tutto lo schermo è libero
			return;
		}
		placeBar();
		g.nextStratum();
		g.fill(x, y, x + W, y + H, 0xFF1A1A1E);
		g.outline(x, y, W, H, 0xFF4E4E58);
		g.text(font, "Drag to move", x + 7, y + 9, 0xFFA5A5AF, true);
		boolean ask = System.currentTimeMillis() < sure;
		for (int i = 0; i < BUTTONS.length; i++) {
			SettingsScreen.box(g, buttonX(i), y + 5, BW, 16, buttonAt(mouseX, mouseY) == i);
			g.centeredText(font, i == 0 && ask ? "Sure?" : BUTTONS[i], buttonX(i) + BW / 2, y + 9, i == 0 && ask ? 0xFFFF5555 : 0xFFFFFFFF);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		int i = event.button() == 0 ? buttonAt(event.x(), event.y()) : -1;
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
	public boolean keyPressed(KeyEvent event) {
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
		Config.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
