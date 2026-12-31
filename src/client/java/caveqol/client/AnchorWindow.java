package caveqol.client;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Finestrella di MoveScreen per un gruppo di riquadri: quale resta fermo
 * (l'anchor), da quale dei nove punti dello schermo si misura, a che distanza,
 * e se i riquadri uniti sono attaccati o con un piccolo spazio.
 */
final class AnchorWindow {
	private static final int W = 132;
	private static final int ROW = 17;
	/** Righe dell'elenco visibili insieme: le altre con la rotella. */
	private static final int ROWS = 6;
	private static final int GRID = 40;
	private static final int BLUE = 0xFF55DDFF;
	private static final int GREEN = 0xFF55FF55;
	private static final int DARK = 0xFF1A1A1E;
	private static final int EDGE = 0xFF4E4E58;
	private static final String[] ICON = {"..#..", ".#.#.", "..#..", "#####", "..#..", "#.#.#", "#.#.#", ".###."};
	private static final String[] STYLES = {"Attached", "Spaced"};

	/** Riquadro cliccato: il gruppo è sempre quello in cui sta adesso. */
	private final Panel member;
	private int x = -1;
	private int y;
	private int first;
	/** Numero che si sta scrivendo: 0 = X, 1 = Y, -1 = nessuno. */
	private int editing = -1;
	private String typed = "";

	AnchorWindow(Panel member) {
		this.member = member;
	}

	Dock.Group group() {
		return Dock.of(member);
	}

	private static List<Panel> list(Dock.Group group) {
		return group.panels;
	}

	private static int rows(Dock.Group group) {
		return Math.min(ROWS, list(group).size());
	}

	private static Panel fixed(Dock.Group group) {
		return group.anchor == null ? group.panels.getFirst() : group.anchor;
	}

	private static int corner(Dock.Group group) {
		return group.anchor == null ? 0 : group.anchor.spot().corner;
	}

	private int gridY(Dock.Group group) {
		return y + 22 + rows(group) * ROW + 13;
	}

	private int height(Dock.Group group) {
		return 22 + rows(group) * ROW + 13 + GRID + 6 + (group.panels.size() > 1 ? 20 : 0);
	}

	/** Accanto al gruppo; poi resta lì, così i pulsanti non scappano da sotto il mouse. */
	private void place(Dock.Group group, int screenW, int screenH) {
		int h = height(group);
		if (x < 0) {
			int left = Math.round(group.x);
			int top = Math.round(group.y);
			int right = Math.round(group.x + group.w * group.s);
			int bottom = Math.round(group.y + group.h * group.s);
			int middle = Math.clamp((left + right - W) / 2, 4, Math.max(4, screenW - W - 4));
			int beside = Math.clamp(top, 4, Math.max(4, screenH - h - 4));
			int[][] places = {{left - W - 10, beside}, {right + 10, beside}, {middle, top - h - 22}, {middle, bottom + 22}};
			for (boolean free : new boolean[] {true, false}) {
				for (int[] at : places) {
					if (x < 0 && at[0] >= 4 && at[0] + W <= screenW - 4 && at[1] >= 4 && at[1] + h <= screenH - 4 && (!free || Dock.empty(at[0] - 2, at[1] - 2, W + 4, h + 4))) {
						x = at[0];
						y = at[1];
					}
				}
			}
			if (x < 0) {
				x = left > screenW / 2 ? 4 : screenW - W - 4;
				y = beside;
			}
		}
		y = Math.clamp(y, 0, Math.max(0, screenH - h));
	}

	boolean covers(double mx, double my) {
		Dock.Group group = group();
		return group != null && x >= 0 && mx >= x && my >= y && mx < x + W && my < y + height(group);
	}

	boolean touches(int ax, int ay, int aw, int ah) {
		Dock.Group group = group();
		return group != null && x >= 0 && ax < x + W && ax + aw > x && ay < y + height(group) && ay + ah > y;
	}

	// ----------------------------------------------------------------- disegno

	/** Riquadro fermo in azzurro e le sue distanze; si vede anche mentre si trascina. */
	void lines(GuiGraphicsExtractor g, Font font, int screenW, int screenH) {
		Dock.Group group = group();
		if (group == null) {
			return;
		}
		Panel p = fixed(group);
		int c = group.column(p);
		float[] point = group.point();
		int px = Math.clamp(Math.round(group.x + point[0] * group.s), 0, screenW);
		int py = Math.clamp(Math.round(group.y + point[1] * group.s), 0, screenH);
		g.nextStratum();
		if (c >= 0) {
			int x0 = Math.round(group.x + group.colX[c] * group.s);
			int y0 = Math.round(group.y + group.top(p) * group.s);
			int x1 = Math.round(group.x + (group.colX[c] + group.colW[c]) * group.s);
			int y1 = Math.round(group.y + (group.top(p) + p.h) * group.s);
			Look.outline(g, x0, y0, x1 - x0, y1 - y0, BLUE);
		}
		int sideX = corner(group) % 3;
		int sideY = corner(group) / 3;
		int toX = sideX == 0 ? 0 : sideX == 1 ? screenW / 2 : screenW;
		int toY = sideY == 0 ? 0 : sideY == 1 ? screenH / 2 : screenH;
		int lineX = Math.min(px, screenW - 1);
		int lineY = Math.min(py, screenH - 1);
		for (int i = Math.min(px, toX); i < Math.max(px, toX); i += 5) {
			Look.fill(g, i, lineY, Math.min(Math.max(px, toX), i + 3), lineY + 1, BLUE);
		}
		for (int i = Math.min(py, toY); i < Math.max(py, toY); i += 5) {
			Look.fill(g, lineX, i, lineX + 1, Math.min(Math.max(py, toY), i + 3), BLUE);
		}
		Look.fill(g, lineX - 1, lineY - 1, lineX + 2, lineY + 2, BLUE);
		// le due targhette fuori dal riquadro, dalla parte da cui si misura
		float[] away = Dock.distance(group);
		String[] text = {"X " + Math.round(away[0]), "Y " + Math.round(away[1])};
		boolean up = sideY == 0 && py >= 32 || sideY == 2 && py > screenH - 32;
		for (int i = 0; i < 2; i++) {
			int w = font.width(text[i]) + 7;
			int tx = Math.clamp(px > screenW / 2 ? px - 5 - w : px + 5, 0, screenW - w);
			int ty = Math.clamp(up ? py - 32 + i * 15 : py + 4 + i * 15, 0, screenH - 13);
			Look.box(g, tx, ty, w, 13, DARK, BLUE);
			g.text(font, text[i], tx + 4, ty + 3, Panel.WHITE, true);
		}
	}

	void draw(GuiGraphicsExtractor g, Font font, int mx, int my, int screenW, int screenH) {
		Dock.Group group = group();
		if (group == null) {
			return;
		}
		if (x >= 0 && !covers(mx, my) && group.touches(x - 2, y - 2, W + 4, height(group) + 4)) {
			// il gruppo ci è finito sotto: si sposta appena il mouse non la sta usando
			x = -1;
		}
		place(group, screenW, screenH);
		int h = height(group);
		g.nextStratum();
		Look.box(g, x, y, W, h, DARK, EDGE);
		icon(g, x + 7, y + 6);
		g.text(font, net.minecraft.network.chat.Component.literal("Anchor").withStyle(Look::title), x + 16, y + 6, Panel.WHITE, true);
		boolean close = close(mx, my);
		g.text(font, "x", x + W - 11, y + 5, close ? Panel.WHITE : 0xFF787882, true);
		Look.fill(g, x + 6, y + 18, x + W - 6, y + 19, EDGE);
		List<Panel> list = list(group);
		int rows = rows(group);
		first = Math.clamp(first, 0, list.size() - rows);
		int right = x + W - 6 - (list.size() > rows ? 5 : 0);
		int over = row(group, mx, my);
		for (int i = 0; i < rows; i++) {
			Panel p = list.get(first + i);
			int ry = y + 22 + i * ROW;
			boolean on = p == fixed(group);
			Look.fill(g, x + 6, ry, right, ry + 16, on ? 0xFF2E2E36 : first + i == over ? 0xFF34343C : 0xFF1E1E23);
			if (on) {
				Look.fill(g, x + 6, ry, x + 8, ry + 16, Look.chosen(GREEN));
				icon(g, right - 9, ry + 4);
			}
			SettingsScreen.icon(g, p, x + 9, ry);
			g.text(font, SettingsScreen.name(p), x + 28, ry + 4, on || first + i == over ? Panel.WHITE : Panel.GRAY, true);
		}
		if (list.size() > rows) {
			int all = rows * ROW - 1;
			int bar = Math.max(10, all * rows / list.size());
			int at = (all - bar) * first / (list.size() - rows);
			Look.fill(g, x + W - 9, y + 22, x + W - 6, y + 22 + all, 0xFF101014);
			Look.fill(g, x + W - 9, y + 22 + at, x + W - 6, y + 22 + at + bar, 0xFF787882);
		}
		int gy = gridY(group);
		g.text(font, "From", x + 7, gy - 10, Panel.GRAY, true);
		Look.box(g, x + 7, gy, GRID, GRID, 0xFF101014, EDGE);
		int dot = dot(group, mx, my);
		for (int i = 0; i < 9; i++) {
			int dx = x + 7 + 3 + i % 3 * 12;
			int dy = gy + 3 + i / 3 * 12;
			boolean on = i == corner(group);
			Look.box(g, dx, dy, 10, 10, on ? 0xFF2E7D32 : i == dot ? 0xFF3C3C45 : 0xFF2C2C33, on ? Look.chosen(GREEN) : i == dot ? 0xFF8A8A98 : EDGE);
		}
		float[] away = Dock.distance(group);
		int button = button(group, mx, my);
		for (int i = 0; i < 2; i++) {
			int ny = numberY(group, i);
			g.text(font, i == 0 ? "X" : "Y", x + 55, ny + 4, Panel.GRAY, true);
			SettingsScreen.box(g, x + 65, ny, 14, 16, button == i * 3);
			g.centeredText(font, "-", x + 72, ny + 4, Panel.WHITE);
			boolean edit = editing == i;
			Look.box(g, x + 81, ny, 28, 16, 0xFF101014, edit ? Look.chosen(GREEN) : button == i * 3 + 1 ? 0xFF8A8A98 : EDGE);
			g.centeredText(font, edit ? typed + (System.currentTimeMillis() / 400 % 2 == 0 ? "_" : " ") : "" + Math.round(away[i]), x + 95, ny + 4, Panel.WHITE);
			SettingsScreen.box(g, x + 111, ny, 14, 16, button == i * 3 + 2);
			g.centeredText(font, "+", x + 118, ny + 4, Panel.WHITE);
		}
		if (group.panels.size() > 1) {
			int sy = gy + GRID + 5;
			int style = style(group, mx, my);
			for (int i = 0; i < 2; i++) {
				SettingsScreen.box(g, x + 6 + i * 61, sy, 59, 16, style == i);
				if (group.gap == (i == 1)) {
					Look.outline(g, x + 6 + i * 61, sy, 59, 16, Look.chosen(GREEN));
				}
				g.centeredText(font, STYLES[i], x + 6 + i * 61 + 29, sy + 4, Panel.WHITE);
			}
		}
	}

	private static void icon(GuiGraphicsExtractor g, int x, int y) {
		for (int j = 0; j < ICON.length; j++) {
			for (int i = 0; i < 5; i++) {
				if (ICON[j].charAt(i) == '#') {
					Look.fill(g, x + i, y + j, x + i + 1, y + j + 1, BLUE);
				}
			}
		}
	}

	// ------------------------------------------------------------------- mouse

	private boolean close(double mx, double my) {
		return mx >= x + W - 15 && mx < x + W && my >= y && my < y + 17;
	}

	private int numberY(Dock.Group group, int i) {
		return gridY(group) + (i == 0 ? 0 : GRID - 16);
	}

	private int row(Dock.Group group, double mx, double my) {
		int i = (int) Math.floor((my - y - 22) / ROW);
		return mx >= x + 6 && mx < x + W - 6 && i >= 0 && i < rows(group) ? first + i : -1;
	}

	private int dot(Dock.Group group, double mx, double my) {
		int i = (int) Math.floor((mx - x - 9) / 12);
		int j = (int) Math.floor((my - gridY(group) - 2) / 12);
		return i >= 0 && i < 3 && j >= 0 && j < 3 ? j * 3 + i : -1;
	}

	/** 0-2 = meno, numero e più della X; 3-5 = della Y. */
	private int button(Dock.Group group, double mx, double my) {
		for (int i = 0; i < 2; i++) {
			int ny = numberY(group, i);
			if (my >= ny && my < ny + 16) {
				return mx >= x + 65 && mx < x + 79 ? i * 3 : mx >= x + 81 && mx < x + 109 ? i * 3 + 1 : mx >= x + 111 && mx < x + 125 ? i * 3 + 2 : -1;
			}
		}
		return -1;
	}

	private int style(Dock.Group group, double mx, double my) {
		int sy = gridY(group) + GRID + 5;
		int i = (int) Math.floor((mx - x - 6) / 61);
		return group.panels.size() > 1 && my >= sy && my < sy + 16 && i >= 0 && i < 2 ? i : -1;
	}

	private void add(Dock.Group group, int axis, int by) {
		editing = -1;
		Dock.distance(group, axis == 1, Math.round(Dock.distance(group)[axis]) + by);
		Config.save();
	}

	/** @return false se la finestrella va chiusa */
	boolean click(double mx, double my, boolean shift) {
		Dock.Group group = group();
		if (group == null || close(mx, my)) {
			return false;
		}
		int button = button(group, mx, my);
		if (button % 3 == 1) {
			editing = button / 3;
			typed = "";
			return true;
		}
		apply();
		group = group();
		int row = row(group, mx, my);
		int dot = dot(group, mx, my);
		int style = style(group, mx, my);
		if (button >= 0) {
			add(group, button / 3, (button % 3 == 0 ? -1 : 1) * (shift ? 10 : 1));
		} else if (row >= 0) {
			Dock.anchor(group, list(group).get(row), corner(group));
		} else if (dot >= 0) {
			Dock.anchor(group, fixed(group), dot);
		} else if (style >= 0) {
			Dock.gap(group, style == 1);
		}
		Config.save();
		return true;
	}

	void scroll(double mx, double my, double amount, boolean shift) {
		Dock.Group group = group();
		if (group == null || amount == 0) {
			return;
		}
		int by = amount > 0 ? 1 : -1;
		int button = button(group, mx, my);
		if (button >= 0) {
			add(group, button / 3, by * (shift ? 10 : 1));
		} else if (row(group, mx, my) >= 0) {
			first -= by;
		}
	}

	// ---------------------------------------------------------------- tastiera

	/** Numero scritto con la tastiera. @return true se il tasto era per lui */
	boolean key(int key) {
		if (editing < 0) {
			return false;
		}
		if (key >= 48 && key <= 57 || key >= 320 && key <= 329) {
			if (typed.length() < 5) {
				typed += (char) ('0' + (key >= 320 ? key - 320 : key - 48));
			}
		} else if (key == 45 || key == 47 || key == 333) {
			// meno: sulla tastiera italiana è un altro tasto
			typed = typed.isEmpty() ? "-" : typed;
		} else if (key == 259) {
			typed = typed.isEmpty() ? "" : typed.substring(0, typed.length() - 1);
		} else if (key == 257 || key == 335 || key == 258) {
			apply();
		} else if (key == 256) {
			editing = -1;
		} else {
			return false;
		}
		return true;
	}

	/** Usa il numero scritto. */
	void apply() {
		Dock.Group group = group();
		int axis = editing;
		editing = -1;
		if (axis >= 0 && group != null && typed.matches("-?\\d+")) {
			Dock.distance(group, axis == 1, Integer.parseInt(typed));
			Config.save();
		}
	}
}
