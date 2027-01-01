package caveqol.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * I colori di inventario, casse e Player Vault: in stile Classic la finestra vanilla in quattro toni (Config.vaultDark), negli altri stili i
 * loro colori. Le misure sono sempre quelle vanilla. Solo sul nostro server; senza la mod si vede la texture del resource pack (Dusk).
 */
public final class MenuTheme {
	static final String[] TONES = {"Light", "Dusk", "Night", "Midnight"};
	/** Colori della finestra chiara e, nello stesso ordine, dei tre toni scuri (blu notte). */
	private static final int[][] THEMES = {
			{0xC6C6C6, 0x8B8B8B, 0xFFFFFF, 0x555555, 0x373737, 0x404040, 0xB4B4B4, 0xA2A2A2, 0x7E7E7E, 0x6E6E6E, 0x6A6A6A, 0xA8A8A8, 0x3A3A3A, 0xD6D6F0, 0xB8B8D0, 0xA0A0A0},
			{0x858994, 0x5F636E, 0xB4B8C4, 0x3B3E48, 0x272932, 0x191B22, 0x7B7F8A, 0x6D717C, 0x565A65, 0x4B4F59, 0x424650, 0x747884, 0x1F2129, 0x9CA2B8, 0x8489A0, 0x3B3E48},
			{0x444855, 0x2F323D, 0x686D7D, 0x22242D, 0x15171E, 0xD2D6E2, 0x414552, 0x363A46, 0x2B2E39, 0x252832, 0x20222B, 0x434754, 0x868B9B, 0x5C627A, 0x50566C, 0x686D7D},
			{0x1E2029, 0x14161D, 0x363A47, 0x0C0D12, 0x08090D, 0xC6CAD8, 0x20222B, 0x191B23, 0x14161C, 0x101218, 0x0D0E13, 0x252833, 0x6A6F80, 0x363B50, 0x2C3042, 0x363A47},
			// gli stili Linear e Ore UI (Look)
			{0x0F1012, 0x16171A, 0x26272C, 0x0A0B0C, 0x26272C, 0xE2E4E7, 0x1C1D21, 0x17181B, 0x121316, 0x0C0D0E, 0x0A0B0C, 0x1C1D21, 0x6B6F78, 0x2A2B31, 0x222328, 0x2B2C31},
			{0x313233, 0x1E1E1F, 0x5A5B5D, 0x242526, 0x000000, 0xFFFFFF, 0x48494A, 0x3E3F41, 0x2A2B2C, 0x2A2B2C, 0x1E1E1F, 0x48494A, 0xA0A1A4, 0x5A5B5D, 0x525355, 0x000000}};
	/** Dietro alle caselle vuote dei menu curati, e la fascia con i pulsanti. */
	private static final int[] FILLER = {0xFF9C9C9C, 0xFF565A65, 0xFF252832, 0xFF101218};
	private static final int[] BAND = {0xFFB0B0B0, 0xFF747884, 0xFF363A46, 0xFF252833};
	/** Quanto si scuriscono le sagome dell'armatura, che nel pack sono chiare. */
	private static final int[] SHAPES = {0xFF9A9A9A, 0xFFFFFFFF, 0xFFC8C8C8, 0xFF909090, 0xFF808080, 0xFFF0F0F0};

	private MenuTheme() {
	}

	static int tone() {
		return Math.clamp(Config.get().vaultDark, 0, 3);
	}

	static int theme() {
		return Look.classic() ? tone() : 3 + Look.style();
	}

	/** Un colore della finestra chiara nel tono scelto. */
	static int c(int light) {
		int[] from = THEMES[0];
		for (int i = 0; i < from.length; i++) {
			if (from[i] == (light & 0xFFFFFF)) {
				return 0xFF000000 | THEMES[theme()][i];
			}
		}
		return light;
	}

	static int filler() {
		return FILLER[tone()];
	}

	static int band() {
		return BAND[tone()];
	}

	public static boolean on() {
		return CaveQol.onCaveServer();
	}

	/** Colore delle scritte "Crafting", "Inventory" e del titolo. */
	public static int label(Screen screen, int vanilla) {
		return on() && (screen instanceof InventoryScreen || screen instanceof ContainerScreen) ? c(0xFF404040) : vanilla;
	}

	public static int shape() {
		return on() ? SHAPES[theme()] : -1;
	}

	static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!Look.classic()) {
			Look.box(g, x, y, w, h, 0xFF1A1A1E, 0xFF4E4E58);
			return;
		}
		// la sagoma vanilla: angoli tolti, luce in alto a sinistra e ombra in basso a destra
		g.fill(x + 2, y, x + w - 3, y + h - 1, 0xFF000000);
		g.fill(x, y + 2, x + w - 1, y + h - 3, 0xFF000000);
		g.fill(x + 1, y + 1, x + w - 2, y + h - 2, 0xFF000000);
		g.fill(x + 3, y + h - 2, x + w - 2, y + h, 0xFF000000);
		g.fill(x + w - 2, y + 3, x + w, y + h - 2, 0xFF000000);
		g.fill(x + w - 3, y + h - 3, x + w - 1, y + h - 1, 0xFF000000);
		g.fill(x + 1, y + 2, x + w - 3, y + h - 3, c(0xFFFFFFFF));
		g.fill(x + 2, y + 1, x + w - 3, y + h - 3, c(0xFFFFFFFF));
		g.fill(x + 3, y + 3, x + w - 1, y + h - 2, c(0xFF555555));
		g.fill(x + 3, y + 3, x + w - 2, y + h - 1, c(0xFF555555));
		g.fill(x + 3, y + 3, x + w - 3, y + h - 3, c(0xFFC6C6C6));
		g.fill(x + w - 3, y + 2, x + w - 2, y + 3, c(0xFFC6C6C6));
		g.fill(x + 2, y + h - 3, x + 3, y + h - 2, c(0xFFC6C6C6));
		g.fill(x + 3, y + 3, x + 4, y + 4, c(0xFFFFFFFF));
		g.fill(x + w - 4, y + h - 4, x + w - 3, y + h - 3, c(0xFF555555));
	}

	/** Una casella 18x18, oggetto escluso. */
	static void slot(GuiGraphicsExtractor g, int x, int y) {
		if (!Look.classic()) {
			Look.fill(g, x, y, x + 18, y + 18, 0xFF2E2E35);
			g.fill(x, y, x + 17, y + 1, 0xFF0A0A0C);
			g.fill(x, y, x + 1, y + 17, 0xFF0A0A0C);
			g.fill(x + 1, y + 17, x + 18, y + 18, 0xFF5C5C68);
			g.fill(x + 17, y + 1, x + 18, y + 18, 0xFF5C5C68);
			return;
		}
		g.fill(x, y, x + 18, y + 18, c(0xFF8B8B8B));
		g.fill(x, y, x + 17, y + 1, c(0xFF373737));
		g.fill(x, y, x + 1, y + 17, c(0xFF373737));
		g.fill(x + 1, y + 17, x + 18, y + 18, c(0xFFFFFFFF));
		g.fill(x + 17, y + 1, x + 18, y + 18, c(0xFFFFFFFF));
	}

	/** Le tre righe e la hotbar, da (7, y). */
	private static void mine(GuiGraphicsExtractor g, int x, int y) {
		for (int n = 0; n < 36; n++) {
			slot(g, x + 7 + n % 9 * 18, y + n / 9 * 18 + (n >= 27 ? 4 : 0));
		}
	}

	/** L'inventario (tasto E), al posto della texture. */
	public static void inventory(GuiGraphicsExtractor g, int x, int y) {
		Look.begin(1);
		window(g, x, y, 176, 166);
		for (int i = 0; i < 4; i++) {
			slot(g, x + 7, y + 7 + i * 18);
			slot(g, x + 97 + i % 2 * 18, y + 17 + i / 2 * 18);
		}
		slot(g, x + 76, y + 61);
		slot(g, x + 153, y + 27);
		mine(g, x, y + 83);
		// il riquadro nero del giocatore
		boolean classic = Look.classic();
		g.fill(x + 25, y + 7, x + 76, y + 79, classic ? c(0xFFFFFFFF) : 0xFF5C5C68);
		g.fill(x + 25, y + 7, x + 75, y + 78, classic ? c(0xFF373737) : 0xFF0A0A0C);
		g.fill(x + 26, y + 8, x + 75, y + 78, 0xFF000000);
		// la freccia
		int arrow = classic ? tone() == 0 ? c(0xFF8B8B8B) : c(0xFFFFFFFF) : 0xFF6E6E78;
		g.fill(x + 135, y + 34, x + 143, y + 37, arrow);
		for (int i = 0; i < 8; i++) {
			g.fill(x + 143 + i, y + 28 + i, x + 144 + i, y + 43 - i, arrow);
		}
	}

	/** Una cassa con l'aspetto vanilla. */
	public static void chest(GuiGraphicsExtractor g, int x, int y, int rows, boolean inventory) {
		Look.begin(1);
		window(g, x, y, 176, inventory ? 114 + rows * 18 : 24 + rows * 18);
		for (int i = 0; i < rows * 9; i++) {
			slot(g, x + 7 + i % 9 * 18, y + 17 + i / 9 * 18);
		}
		if (inventory) {
			mine(g, x, y + rows * 18 + 31);
		}
	}
}
