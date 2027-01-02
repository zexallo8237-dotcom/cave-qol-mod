package caveqol.client;

import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** I due pulsanti in basso a sinistra, accanto a quelli di JEI: lo stile della mod e, in Classic, il tono di inventario e casse. */
public final class ThemeButtons {
	private static final boolean JEI = FabricLoader.getInstance().isModLoaded("jei");
	private static final int SIZE = 20;
	/** I due pulsanti di JEI finiscono a 48. */
	private static final int LEFT = JEI ? 50 : 6;
	private static final int[][] INK = {{0xFF000000, 0xFFC8C8C8}, {0xFF3C3C3C, 0xFF6C6C6C}};
	/** Stili: finestra smussata, finestra tonda, pulsante in rilievo. */
	private static final String[][] STYLES = {
			{"###########", "#.........#", "###########", "#.........#", "#.........#", "#.........#", "#.........#", "#.........#", "###########"},
			{"..#######..", ".#.......#.", "#.........#", "#.........#", "#.........#", "#.........#", "#.........#", ".#.......#.", "..#######.."},
			{"###########", "#.........#", "#.........#", "#.........#", "#.........#", "#.........#", "###########", "###########", "###########"}};
	/** Toni: sole, sole basso, luna, luna con le stelle. */
	private static final String[][] SKY = {
			{"....#....", ".#..#..#.", "...###...", "..#####..", "#########", "..#####..", "...###...", ".#..#..#.", "....#...."},
			{".........", "....#....", ".#.....#.", "...###...", "..#####..", "#.#####.#", ".........", "#########", "........."},
			{"...###...", "..##.....", ".###.....", ".###.....", ".###.....", ".####...#", "..######.", "...####..", "........."},
			{"..##...#.", ".##......", "###...#..", "###......", "###.....#", "####.....", ".####..#.", "..#####..", "........."}};

	private ThemeButtons() {
	}

	private static boolean shown(Screen screen) {
		// la pagina delle ricette di JEI non ha caselle del gioco, ma segue stile e colori anche lei
		boolean menu = screen instanceof AbstractContainerScreen<?> || screen != null && screen.getClass().getName().startsWith("mezz.jei.");
		return menu && Config.get().themeButtons && MenuTheme.on();
	}

	/** @return 0 stile, 1 tono, -1 nessuno */
	private static int at(Screen screen) {
		double x = Dock.mouseX() - LEFT;
		double y = Dock.mouseY() - (screen.height - 26);
		if (!shown(screen) || y < 0 || y >= SIZE || x < 0 || x >= 42 || x >= SIZE && x < 22) {
			return -1;
		}
		return x < SIZE ? 0 : 1;
	}

	/** @return true se il clic era su un pulsante */
	public static boolean button(int button, boolean pressed) {
		Minecraft mc = Minecraft.getInstance();
		Screen screen = mc.gui.screen();
		int at = screen == null ? -1 : at(screen);
		if (at < 0 || button > 1 || !mc.player.containerMenu.getCarried().isEmpty()) {
			return false;
		}
		if (!pressed || at == 1 && !Look.classic()) {
			return true;
		}
		Config c = Config.get();
		int step = button == 1 ? -1 : 1;
		if (at == 0) {
			c.style = Math.floorMod(Look.style() + step, Look.NAMES.length);
		} else {
			c.vaultDark = Math.floorMod(MenuTheme.tone() + step, MenuTheme.TONES.length);
		}
		Config.save();
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
		return true;
	}

	public static void draw(Screen screen, GuiGraphicsExtractor g) {
		if (!shown(screen)) {
			return;
		}
		int y = screen.height - 26;
		int at = at(screen);
		for (int i = 0; i < 2; i++) {
			int x = LEFT + i * 22;
			boolean enabled = i == 0 || Look.classic();
			if (JEI) {
				JeiLink.button(g, x, y, SIZE, enabled, at == i);
			} else {
				g.fill(x, y, x + SIZE, y + SIZE, 0xFF000000);
				g.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, !enabled ? 0xFF2C2C2C : at == i ? 0xFF7C86BE : 0xFF6F6F6F);
			}
			String[] rows = i == 0 ? STYLES[Look.style()] : SKY[MenuTheme.tone()];
			glyph(g, x + (SIZE - rows[0].length()) / 2, y + (SIZE - rows.length + 1) / 2, rows, INK[enabled ? 0 : 1]);
		}
		if (at >= 0) {
			g.setTooltipForNextFrame(Minecraft.getInstance().font, tooltip(at).stream().map(Component::getVisualOrderText).toList(), (int) Dock.mouseX(), (int) Dock.mouseY());
		}
	}

	private static List<Component> tooltip(int at) {
		if (at == 0) {
			return List.of(PinData.legacy("&fStyle: &e" + Look.NAMES[Look.style()]), PinData.legacy("&7Changes the whole mod."), PinData.legacy("&7Click: next, right-click: back."));
		}
		if (!Look.classic()) {
			return List.of(PinData.legacy("&7Colors"), PinData.legacy("&7Only with the &fClassic &7style."));
		}
		return List.of(PinData.legacy("&fColors: &e" + MenuTheme.TONES[MenuTheme.tone()]), PinData.legacy("&7Inventory, chests, vaults and JEI."), PinData.legacy("&7Click: darker, right-click: lighter."));
	}

	/** Come i simboli di JEI: contorno nero, dentro grigio chiaro. */
	private static void glyph(GuiGraphicsExtractor g, int x, int y, String[] rows, int[] ink) {
		for (int pass = 0; pass < 2; pass++) {
			for (int j = 0; j < rows.length; j++) {
				for (int i = 0; i < rows[j].length(); i++) {
					if (rows[j].charAt(i) == '#') {
						if (pass == 0) {
							g.fill(x + i - 1, y + j, x + i + 2, y + j + 1, ink[0]);
							g.fill(x + i, y + j - 1, x + i + 1, y + j + 2, ink[0]);
						} else {
							g.fill(x + i, y + j, x + i + 1, y + j + 1, ink[1]);
						}
					}
				}
			}
		}
	}
}
