package caveqol.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * La pagina di JEI nello stile e nel colore scelti per gli altri menu (MenuTheme, Look), al posto delle sue texture e di quelle dei
 * resource pack. Ogni pezzo si riconosce dal nome della sua texture. Solo sul nostro server; qui non si usano classi di JEI.
 */
public final class JeiTheme {
	/** Scheda di una ricetta: fondo, contorno, luce in alto. Nei toni scuri è più scura della finestra, così i testi si leggono. */
	private static final int[][] CARD = {{0xFFC6C6C6, 0xFF999999, 0xFFD8D8D8}, {0xFF4B4F59, 0xFF3B3E48, 0xFF5F636E}, {0xFF2B2E39, 0xFF1E2029, 0xFF3C404D}, {0xFF14161C, 0xFF0A0B0F, 0xFF252833}};
	/** Casella: fondo, ombra, luce. */
	private static final int[][] SLOT = {{0xFF8B8B8B, 0xFF373737, 0xFFFFFFFF}, {0xFF353842, 0xFF22242C, 0xFF7B7F8A}, {0xFF1E2029, 0xFF12141A, 0xFF525766}, {0xFF0B0C10, 0xFF050507, 0xFF2F3344}};
	/** Pulsante: fondo, luce, ombra, fondo sotto al mouse. */
	private static final int[][] BUTTON = {{}, {0xFF6A6E7A, 0xFF9094A0, 0xFF444853, 0xFF7E8392}, {0xFF3D414E, 0xFF5B6070, 0xFF262933, 0xFF50556A}, {0xFF242732, 0xFF3A3F4F, 0xFF14161D, 0xFF343949}};
	/** Freccia vuota e piena, per ogni tema. */
	private static final int[][] ARROW = {{0xFF8B8B8B, 0xFFFFFFFF}, {0xFF9CA2B8, 0xFFFFFFFF}, {0xFF686D7D, 0xFFD2D6E2}, {0xFF4A5064, 0xFFC6CAD8}, {0xFF5A5D66, 0xFFE2E4E7}, {0xFF929398, 0xFFFFFFFF}};
	private static final int INK = 0xFFC8CCD8;
	private static final String[] BOOKMARKS = {"................", "................", "...........#....", "..........###...", ".........#.#.#..", "...........#....", "...#####...#....", "...#####........",
			"...#####........", "...#####........", "...#####........", "...##.##........", "...#...#........"};
	private static final String[] CRAFTABLE = {"................", "................", "...........#....", "..........###...", ".........#.#.#..", "...........#....", "...........#....", ".....#..........",
			".....#..........", "...#####........", ".....#..........", ".....#.........."};

	private JeiTheme() {
	}

	/** Le scritte nelle ricette devono essere chiare; solo con on(). */
	public static boolean dark() {
		return MenuTheme.theme() != 0;
	}

	/** @return true se il pezzo è stato disegnato qui */
	public static boolean area(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
		if (!MenuTheme.on() || w < 1 || h < 1) {
			return false;
		}
		switch (name) {
			case "gui_background", "ingredient_list_background", "bookmark_list_background", "recipe_preview_background", "interactive_ingredient_tooltip_background" -> MenuTheme.window(g, x, y, w, h);
			case "single_recipe_background" -> card(g, x, y, w, h);
			case "recipe_catalyst_slot_background", "ingredient_list_slot_background", "bookmark_list_slot_background", "scrollbar_background" -> slot(g, x, y, w, h);
			case "catalyst_tab" -> side(g, x, y, w, h, false);
			case "recipe_options_tab" -> side(g, x, y, w, h, true);
			case "scrollbar_marker" -> {
				if (Look.classic()) {
					g.fill(x, y, x + w, y + h, MenuTheme.c(0xFF555555));
					g.fill(x, y, x + w - 1, y + h - 1, MenuTheme.c(0xFFFFFFFF));
					g.fill(x + 1, y + 1, x + w - 1, y + h - 1, MenuTheme.c(0xFFC6C6C6));
				} else {
					Look.button(g, x, y, w, h, false);
				}
			}
			case "button_disabled", "button_enabled", "button_highlight", "button_pressed", "button_pressed_highlighted" -> {
				return button(g, name.substring(7), x, y, w, h);
			}
			case "search_background", "completion_overlay_background" -> {
				if (Look.classic()) {
					return false;
				}
				Look.box(g, x, y, w, h, 0xFF101014, 0xFF4E4E58);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Un pezzo di misura fissa; i quattro tagli servono alle frecce che si riempiono. */
	public static boolean sprite(GuiGraphicsExtractor g, String name, int x, int y, int top, int bottom, int left, int right) {
		if (!MenuTheme.on()) {
			return false;
		}
		switch (name) {
			case "slot" -> slot(g, x, y, 18, 18);
			case "output_slot" -> slot(g, x, y, 26, 26);
			case "tab_selected" -> tab(g, x, y, true);
			case "tab_unselected" -> tab(g, x, y, false);
			case "recipe_arrow", "recipe_arrow_filled" -> {
				int color = ARROW[MenuTheme.theme()][name.endsWith("filled") ? 1 : 0];
				for (int j = Math.max(1, top); j < Math.min(16, 16 - bottom); j++) {
					// l'asta alta 3 e la punta
					int from = Math.max(left, Math.abs(j - 8) < 2 ? 0 : 14);
					int to = Math.min(22 - right, 22 - Math.abs(j - 8));
					if (from < to) {
						g.fill(x + from, y + j, x + to, y + j + 1, color);
					}
				}
			}
			case "recipe_plus_sign" -> {
				int color = ARROW[MenuTheme.theme()][0];
				g.fill(x + 5, y, x + 8, y + 13, color);
				g.fill(x, y + 5, x + 5, y + 8, color);
				g.fill(x + 8, y + 5, x + 13, y + 8, color);
			}
			case "icons/bookmarks_first", "icons/craftable_first" -> {
				if (!dark()) {
					return false;
				}
				String[] rows = name.contains("book") ? BOOKMARKS : CRAFTABLE;
				for (int j = 0; j < rows.length; j++) {
					for (int i = 0; i < 16; i++) {
						if (rows[j].charAt(i) == '#') {
							g.fill(x + i, y + j, x + i + 1, y + j + 1, INK);
						}
					}
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** I colori delle scritte di JEI, che di suo sono pensati per il fondo chiaro. */
	public static int color(String name, int color) {
		if (!MenuTheme.on()) {
			return color;
		}
		if (name.equals("PAGE_NAVIGATION_BACKGROUND")) {
			return Look.linear() ? 0xFF1A1B1F : Look.ore() ? 0xFF1E1E1F : dark() ? 0x48000000 : color;
		}
		if (!dark()) {
			return color;
		}
		return switch (name) {
			case "RECIPE_TEXT_WIDGET_TEXT", "RECIPE_SCROLL_BOX_TEXT" -> 0xFFE2E4E7;
			case "RECIPE_BREWING_STEPS_TEXT", "RECIPE_COMPOSTING_CHANCE_TEXT", "RECIPE_COOKING_EXPERIENCE_TEXT", "RECIPE_COOKING_TIME_TEXT", "RECIPE_FUEL_SMELT_COUNT_TEXT", "TAG_INFORMATION_TEXT" -> 0xFFB4B8C4;
			default -> color;
		};
	}

	private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!Look.classic()) {
			Look.box(g, x, y, w, h, 0xFF1E1E23, 0xFF3A3A44);
			return;
		}
		int[] c = CARD[MenuTheme.tone()];
		g.fill(x + 1, y, x + w - 1, y + h, c[1]);
		g.fill(x, y + 1, x + w, y + h - 1, c[1]);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c[0]);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, c[2]);
	}

	private static void slot(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean classic = Look.classic();
		int[] c = SLOT[MenuTheme.tone()];
		int dark = classic ? c[1] : 0xFF0A0A0C;
		int light = classic ? c[2] : Look.linear() ? 0xFF2E3037 : 0xFF5C5C68;
		if (classic) {
			g.fill(x, y, x + w, y + h, c[0]);
		} else {
			Look.fill(g, x, y, x + w, y + h, 0xFF2E2E35);
		}
		g.fill(x, y, x + w - 1, y + 1, dark);
		g.fill(x, y, x + 1, y + h - 1, dark);
		g.fill(x + 1, y + h - 1, x + w, y + h, light);
		g.fill(x + w - 1, y + 1, x + w, y + h, light);
	}

	private static boolean button(GuiGraphicsExtractor g, String state, int x, int y, int w, int h) {
		boolean over = state.endsWith("highlight") || state.endsWith("highlighted");
		boolean pressed = state.startsWith("pressed");
		boolean off = state.equals("disabled");
		if (!Look.classic()) {
			if (off) {
				Look.box(g, x, y, w, h, 0xFF1E1E23, 0xFF3A3A44);
			} else {
				Look.button(g, x, y, w, h, over || pressed);
			}
			return true;
		}
		int tone = MenuTheme.tone();
		if (tone == 0) {
			return false;
		}
		int[] c = BUTTON[tone];
		g.fill(x, y, x + w, y + h, over && !off ? 0xFFFFFFFF : 0xFF000000);
		if (off) {
			g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c[2]);
			return true;
		}
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, pressed ? c[1] : c[2]);
		g.fill(x + 1, y + 1, x + w - 2, y + h - 2, pressed ? c[2] : c[1]);
		g.fill(x + 2, y + 2, x + w - 2, y + h - 2, over ? c[3] : c[0]);
		return true;
	}

	/** Linguetta di una categoria, 24x24: la finestra comincia 21 pixel più in basso. */
	private static void tab(GuiGraphicsExtractor g, int x, int y, boolean selected) {
		g.enableScissor(x, y, x + 24, y + (selected ? 24 : 21));
		if (!Look.classic()) {
			if (selected) {
				g.disableScissor();
				g.enableScissor(x, y, x + 24, y + 22);
				MenuTheme.window(g, x, y, 24, 34);
				g.disableScissor();
				Look.fill(g, x + 1, y + 20, x + 23, y + 24, 0xFF1A1A1E);
				return;
			}
			Look.box(g, x, y, 24, 34, 0xFF26262C, 0xFF3A3A44);
			g.disableScissor();
			return;
		}
		MenuTheme.window(g, x, y, 24, 34);
		if (selected) {
			int light = MenuTheme.c(0xFFFFFFFF);
			g.fill(x, y + 22, x + 1, y + 24, light);
			g.fill(x + 1, y + 23, x + 2, y + 24, light);
			g.fill(x + 23, y + 22, x + 24, y + 24, light);
			g.fill(x + 22, y + 23, x + 23, y + 24, light);
		} else {
			g.fill(x + 3, y + 3, x + 21, y + 21, MenuTheme.c(0xFF8B8B8B));
		}
		g.disableScissor();
	}

	/** Linguetta a sinistra della finestra, che comincia 6 pixel prima del suo bordo destro. low = finisce in basso insieme alla finestra. */
	private static void side(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean low) {
		int edge = x + w - 6;
		if (!Look.classic()) {
			g.enableScissor(x, y, edge + 1, y + h);
			MenuTheme.window(g, x, y, w + 12, h);
			g.disableScissor();
			Look.fill(g, edge - 1, y + 2, edge + 2, y + h - 1, 0xFF1A1A1E);
			if (low && Look.linear()) {
				// l'angolo tondo della finestra, che qui resterebbe in mezzo
				Look.fill(g, edge - 1, y + h - 8, edge + 8, y + h, 0xFF1A1A1E);
			}
			return;
		}
		g.enableScissor(x, y, x + w - 2, y + h);
		MenuTheme.window(g, x, y, w + 12, h);
		int light = MenuTheme.c(0xFFFFFFFF);
		g.fill(edge + 1, y, edge + 3, y + 1, light);
		if (!low) {
			g.fill(edge + 1, y + h - 1, edge + 3, y + h, light);
			g.fill(edge + 2, y + h - 2, edge + 3, y + h - 1, light);
			g.fill(edge + 3, y + h - 2, edge + 4, y + h, MenuTheme.c(0xFFC6C6C6));
		}
		g.disableScissor();
	}
}
