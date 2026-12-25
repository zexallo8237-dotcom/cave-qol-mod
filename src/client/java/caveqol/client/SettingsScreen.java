package caveqol.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** Impostazioni: categorie a sinistra, opzioni a destra, spiegazione in basso. */
public class SettingsScreen extends Screen {
	private static final int W = 340;
	private static final int H = 240;
	private static final int SIDE = 90;
	/** Altezza di una scheda. */
	private static final int TAB = 14;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int SUB = 0xFFA5A5AF;
	private static final int BACK = 0xFF1A1A1E;
	private static final int MID = 0xFF2E2E35;
	private static final int EDGE = 0xFF4E4E58;
	private static final int ON = 0xFF55FF55;
	private static final int OFF = 0xFF787882;
	private static final String[] TABS = {"Menus", "Panels", "Scoreboard", "Pinned Recipe", "Commissions", "Guild Quests", "Guild Sack", "Collections", "Timers", "Session", "Drop Goals", "Compass", "Rare Drops", "Mobs", "Mob Models"};
	private static final String CUSTOM = "Custom";
	private static final String[][] COLORS = {{"Gray", Config.GRAY}, {"White", "F0F0F5"}, {"Gold", "FFAA00"}, {"Aqua", "55DDFF"},
			{"Green", "55FF55"}, {"Purple", "AA55FF"}, {"Pink", "FF7AC8"}, {CUSTOM, null}};
	/** Schede (TABS). */
	static final int PANELS = 1;
	static final int BOARD = 2;
	static final int PIN = 3;
	static final int COMMISSIONS = 4;
	static final int GUILD = 5;
	static final int SACK = 6;
	static final int COLLECTIONS = 7;
	static final int TIMERS = 8;
	static final int SESSION = 9;
	static final int GOALS = 10;
	static final int COMPASS = 11;
	static final int DROPS = 12;
	static final int MOBS = 13;
	static final int MODELS = 14;
	/** Riga di Border Color nella scheda Panels. */
	private static final int COLOR_ROW = 8;
	private static int tab;

	/** Scheda aperta (TABS). */
	static int tab() {
		return tab;
	}

	private sealed interface Option {
		String name();

		String help();
	}

	private record Toggle(String name, String help, BooleanSupplier get, Consumer<Boolean> set) implements Option {
	}

	private record Slider(String name, String help, int min, int max, int step, IntSupplier get, IntConsumer set) implements Option {
	}

	/** Scelta tra più valori: ogni clic passa al prossimo. */
	private record Choice(String name, String help, String[] values, IntSupplier get, IntConsumer set) implements Option {
	}

	private record Color(String name, String help) implements Option {
	}

	private record Button(String name, int x, Runnable action) {
	}

	private final Screen parent;
	private final List<Option> options = new ArrayList<>();
	private final List<Button> buttons = new ArrayList<>();
	private int x;
	private int y;
	private Slider dragging;
	private boolean colorsOpen;
	private boolean custom;
	private EditBox hex;
	private long drawn;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Cave QoL"));
		this.parent = parent;
		custom = colorName().equals(CUSTOM);
	}

	@Override
	protected void init() {
		x = (width - W) / 2;
		y = Math.max(0, (height - H) / 2);
		dragging = null;
		colorsOpen = false;
		options.clear();
		buttons.clear();
		hex = null;
		Config c = Config.get();
		int right = x + W - 10;
		if (tab == 0) {
			options.add(new Toggle("Still Menu Icons", "Icons in the server menus no longer jump to the cursor when you click them.",
					() -> c.stillMenuIcons, v -> c.stillMenuIcons = v));
			options.add(new Toggle("Custom Heart of the Cave", "Shows the whole Heart of the Cave on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullHotc, v -> c.fullHotc = v));
			options.add(new Toggle("Custom Guild Tree", "Shows the whole Guild Tree on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullGuildTree, v -> c.fullGuildTree = v));
			options.add(new Toggle("Custom Enchant Library", "Shows all the trees of the Enchant Library on one screen. Turn it off to go back to the normal server menu.",
					() -> c.fullLibrary, v -> c.fullLibrary = v));
			options.add(new Toggle("Search in Menus", "Type in the search bar of JEI: in the open menu the items that don't match turn dark. Write # to search in the descriptions.",
					() -> c.menuSearch, v -> c.menuSearch = v));
			options.add(new Toggle("Lock Items", "Hover an item in your inventory and press L to lock it: it can't be dropped, traded or put in the Trash.", () -> c.itemLock, v -> c.itemLock = v));
			options.add(new Toggle("Update Messages", "Tells you in chat, once an hour, when there is a new version of this mod.", () -> c.updateMessages, v -> c.updateMessages = v));
		} else if (tab == COMMISSIONS) {
			options.add(show("Shows your active commissions in their own panel.", c.commissions));
			options.add(new Toggle("Keep in Scoreboard", "Also keeps the pinned commissions in the scoreboard.",
					() -> c.commissionsInScoreboard, v -> c.commissionsInScoreboard = v));
			options.add(size(Panel.COMMISSIONS));
			reset(right, Panel.COMMISSIONS, c::resetCommissions);
		} else if (tab == GUILD) {
			options.add(show("Shows the quests of your guild and when they change.", c.guildQuests));
			options.add(new Toggle("Keep in Scoreboard", "Also keeps the pinned guild quests in the scoreboard.",
					() -> c.guildInScoreboard, v -> c.guildInScoreboard = v));
			options.add(new Toggle("Hide Completed", "Hides the quests you have finished. When all are done the panel disappears, and Timers shows when new ones come.",
					() -> c.guildHideDone, v -> c.guildHideDone = v));
			options.add(size(Panel.GUILD));
			reset(right, Panel.GUILD, c::resetGuild);
		} else if (tab == SACK) {
			options.add(show("Shows how much your guild needs for the next bonus of each resource. Click it to donate.", c.guildSack));
			options.add(new Choice("Resources", "Closest: only the ones nearest to their next level.", QuestPanel.ROWS, () -> c.sackRows, v -> c.sackRows = v));
			options.add(size(Panel.SACK));
			reset(right, Panel.SACK, c::resetSack);
		} else if (tab == COLLECTIONS) {
			options.add(show("Shows how much you need for the next level of your collections. Click one to open it.", c.collections));
			options.add(new Choice("Collections", "Currently Mining: only the one of the last block you mined. All: every collection you have started.", QuestPanel.COLLECTION_ROWS, () -> c.collectionRows, v -> c.collectionRows = v));
			options.add(new Choice("Levels", "Not Maxed: hides the collections at their last level.", QuestPanel.COLLECTION_LEVELS, () -> c.collectionLevels, v -> c.collectionLevels = v));
			options.add(size(Panel.COLLECTIONS));
			reset(right, Panel.COLLECTIONS, c::resetCollections);
		} else if (tab == TIMERS) {
			options.add(show("Shows how long until the next weather, the new guild quests and your abilities. Click one to open its menu.", c.timers));
			options.add(new Choice("Style", "Strip: only icons and times. List: also the names.", TimersPanel.STYLES, () -> c.timerStyle, v -> c.timerStyle = v));
			options.add(size(Panel.TIMERS));
			reset(right, Panel.TIMERS, c::resetTimers);
		} else if (tab == SESSION) {
			options.add(show("Shows what you did since you joined. The time stops when you don't mine for a minute.", c.session));
			options.add(new Choice("Style", "Short: only the speed. Full: also what you collected.", SessionPanel.STYLES, () -> c.sessionStyle, v -> c.sessionStyle = v));
			options.add(new Choice("Show Speed", "Blocks and Mining XP per hour or per minute.", SessionPanel.RATES, () -> c.sessionRate, v -> c.sessionRate = v));
			options.add(new Choice("Update Every", "How often the numbers change. Rare drops are always shown at once.", SessionPanel.UPDATES, () -> c.sessionUpdate, v -> c.sessionUpdate = v));
			options.add(size(Panel.SESSION));
			buttons.add(new Button("Restart", right - 228, SessionPanel::restart));
			reset(right, Panel.SESSION, c::resetSession);
		} else if (tab == GOALS) {
			options.add(show("Shows how many kills are left at most for the drops you want. Right-click a mob in the Mob Index to add its drop.", c.goals));
			options.add(new Choice("Style", "List: up to three drops. Full and Compact: only the last one you added.", GoalsPanel.STYLES, () -> c.goalStyle, v -> c.goalStyle = v));
			options.add(size(Panel.GOALS));
			reset(right, Panel.GOALS, c::resetGoals);
		} else if (tab == COMPASS) {
			options.add(new Choice("Compass", "Right-click a place in Fast Travel to see where it is. Always: the compass is there even without a place.", Compass.MODES, () -> c.compass, v -> c.compass = v));
			reset(right, null, () -> c.compass = 0);
		} else if (tab == DROPS) {
			options.add(new Toggle("Show Alerts", "Shows an alert when you find a rare drop.", () -> c.dropAlerts, v -> c.dropAlerts = v));
			options.add(new Choice("Style", "By Rarity: Legendary drops in the center, the others in the corner.", DropAlert.STYLES, () -> c.dropStyle, v -> c.dropStyle = v));
			options.add(new Choice("Corner", "Where the small alerts appear.", DropAlert.CORNERS, () -> c.dropCorner, v -> c.dropCorner = v));
			options.add(new Choice("From Rarity", "Drops less rare than this don't show an alert.", DropAlert.RARITIES, () -> c.dropRarity, v -> c.dropRarity = v));
			options.add(new Toggle("Sound", "Plays a sound with the alert.", () -> c.dropSound, v -> c.dropSound = v));
			reset(right, null, c::resetDrops);
		} else if (tab == MOBS) {
			options.add(new Toggle("Health Bars", "Shows a health bar above the mobs instead of their name.", () -> c.mobBars, v -> c.mobBars = v));
			options.add(new Choice("Bar Style", "Minimal: the name only shows for a moment when you hit the mob.", MobBars.STYLES, () -> c.barStyle, v -> c.barStyle = v));
			options.add(new Slider("Bar Size", "How big the health bars are.", 50, 200, 5, () -> c.barSize, v -> c.barSize = v));
			options.add(new Toggle("Damage Numbers", "Shows the damage you deal with new numbers.", () -> c.damageNumbers, v -> c.damageNumbers = v));
			options.add(new Choice("Number Style", "Sum: quick hits on the same mob add up to one number.", DamageNumbers.STYLES, () -> c.damageStyle, v -> c.damageStyle = v));
			options.add(new Slider("Number Size", "How big the damage numbers are.", 50, 200, 5, () -> c.damageSize, v -> c.damageSize = v));
			reset(right, null, c::resetMobs);
		} else if (tab == MODELS) {
			options.add(new Toggle("New Mob Models", "Every ore mob has its own look and moves in its own way.", () -> c.mobModels, v -> c.mobModels = v));
			options.add(new Toggle("Spawn Animations", "Each new mob appears in its own way, with more effects if it is rare.", () -> c.mobSpawns, v -> c.mobSpawns = v));
			options.add(new Toggle("Kill Effects", "Shows the kill effects from /cosmetics on the mob itself. Off: only particles.", () -> c.mobKills, v -> c.mobKills = v));
			reset(right, null, c::resetModels);
		} else if (tab == BOARD) {
			options.add(new Toggle("Scoreboard as Panels", "Turns the scoreboard on the right into panels you can move and join. Off: the normal scoreboard is back.", () -> c.boardPanels, c::showBoard));
			options.add(new Toggle("Title", "Shows the name of the server.", () -> c.board.show, v -> c.board.show = v));
			options.add(new Toggle("Mining Level", "Shows your Mining level and how much exp you need for the next one.", () -> c.mining.show, v -> c.mining.show = v));
			options.add(new Toggle("Pet", "Shows the level and exp of the pet you summoned.", () -> c.pet.show, v -> c.pet.show = v));
			options.add(new Toggle("Party", "Shows the members of your party and their health.", () -> c.party.show, v -> c.party.show = v));
			options.add(new Toggle("Objectives", "Shows your next objectives from the Guide.", () -> c.objectives.show, v -> c.objectives.show = v));
			options.add(size(Panel.BOARD));
			buttons.add(new Button("Join All", right - 228, () -> {
				c.attachBoard(true);
				rebuildWidgets();
			}));
			reset(right, null, c::resetBoard);
		} else if (tab == PIN) {
			options.add(show("Shows the pinned recipe in its own panel.", c.pin));
			options.add(new Toggle("Only Missing Items", "Hides the items you already have enough of.", () -> c.onlyMissing, v -> c.onlyMissing = v));
			options.add(new Toggle("Keep in Scoreboard", "Also keeps the pinned recipe in the scoreboard.", () -> c.keepInScoreboard, v -> c.keepInScoreboard = v));
			options.add(size(Panel.PIN));
			reset(right, Panel.PIN, c::resetPanel);
		} else {
			options.add(new Toggle("Merge Panels", "Drag a panel next to another one to join them. Drag its title to move it or to take it out.", () -> c.mergePanels, v -> {
				if (!v) {
					Dock.splitAll();
				}
				c.mergePanels = v;
			}));
			options.add(new Choice("Merge Animation", "How two panels join.", MergeAnim.NAMES, () -> c.mergeAnimation, v -> c.mergeAnimation = v));
			options.add(new Toggle("Align Panels", "A panel you drag sticks to the edges of the other panels and of the screen when it is close.", () -> c.alignPanels, v -> c.alignPanels = v));
			options.add(new Choice("Hide in Menus", "Hides the panels on this side of the screen while your inventory or a menu is open. To move them, open the chat.", Dock.HIDE, () -> c.hideInMenus, v -> c.hideInMenus = v));
			options.add(new Toggle("Border", "Draws a line around the panels.", () -> c.border, v -> c.border = v));
			options.add(new Toggle("Colored Edge", "Draws a colored line on the left of each panel, with its own color, like in the scoreboard.", () -> c.accents, v -> c.accents = v));
			options.add(new Slider("Background", "How dark the panels are behind the text.", 0, 100, 5, () -> c.background, v -> c.background = v));
			options.add(new Slider("Blur", "How blurry the world behind the panels is.", 0, 100, 5, () -> c.blur, v -> c.blur = v));
			options.add(new Color("Border Color", "Color of the border and of the lines in the panels."));
			buttons.add(new Button("Reset", right - 150, () -> {
				c.resetLook();
				custom = false;
				rebuildWidgets();
			}));
			if (custom) {
				hex = new EditBox(font, right - 104 - 52, optionY(COLOR_ROW) - 3, 48, 14, Component.literal("Color"));
				hex.setMaxLength(7);
				hex.setValue(c.borderColor);
				hex.setResponder(text -> {
					String value = text.startsWith("#") ? text.substring(1) : text;
					boolean valid = value.matches("[0-9A-Fa-f]{6}");
					hex.setTextColor(valid ? WHITE : 0xFFFF5555);
					if (valid) {
						c.borderColor = value.toUpperCase();
					}
				});
				addRenderableWidget(hex);
			}
		}
		buttons.add(new Button("Done", right - 72, this::onClose));
	}

	private static Toggle show(String help, Config.Spot spot) {
		return new Toggle("Show Panel", help + " Its look is in the Panels tab.", () -> spot.show, v -> spot.show = v);
	}

	private static Slider size(Panel panel) {
		return new Slider("Size", "How big the panel is, with the ones joined to it. You can also drag its corner or use the mouse wheel on it.", 50, 200, 5, () -> panel.spot().size, v -> Dock.resize(panel, v));
	}

	private void reset(int right, Panel panel, Runnable action) {
		buttons.add(new Button("Reset", right - 150, () -> {
			if (panel != null) {
				Dock.leave(panel);
			}
			action.run();
			// le opzioni leggono il riquadro: dopo il reset è un altro
			rebuildWidgets();
		}));
	}

	private static String colorName() {
		for (String[] color : COLORS) {
			if (Config.get().borderColor.equalsIgnoreCase(color[1])) {
				return color[0];
			}
		}
		return CUSTOM;
	}

	/** La finestra copre questo punto: lì il riquadro non prende i clic. */
	public boolean covers(double mx, double my) {
		return in(mx, my, x, y, W, H) || colorsOpen && in(mx, my, dropX(), listY(), 104, COLORS.length * 13 + 2) || dragging != null;
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	/** Panels ha una riga in più sopra all'esempio. */
	private static int step() {
		return tab == PANELS ? 13 : 17;
	}

	private int optionY(int i) {
		return y + 10 + i * step();
	}

	private int dropX() {
		return x + W - 10 - 104;
	}

	private int listY() {
		// sotto la riga del colore, o sopra se non c'è posto
		int below = optionY(COLOR_ROW) + 12;
		int size = COLORS.length * 13 + 2;
		return below + size <= height ? below : optionY(COLOR_ROW) - 4 - size;
	}

	private int optionAt(double mx, double my) {
		for (int i = 0; i < options.size(); i++) {
			if (in(mx, my, x + SIDE + 1, optionY(i) - 4, W - SIDE - 2, step())) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// niente sfocatura del gioco: qui si deve vedere bene l'aspetto del riquadro
		g.fill(0, 0, width, height, 0x60000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Dock.draw(g, true);
		DropAlert.draw(g);
		if (tab == COMPASS) {
			Compass.draw(g, true);
		}
		g.nextStratum();
		g.fill(x, y, x + W, y + H, BACK);
		g.outline(x, y, W, H, EDGE);
		g.fill(x + SIDE, y + 1, x + SIDE + 1, y + H - 1, EDGE);
		g.text(font, Component.literal("Cave QoL").withStyle(s -> s.withBold(true)), x + 10, y + 10, WHITE, true);
		for (int i = 0; i < TABS.length; i++) {
			int ty = y + 24 + i * TAB;
			boolean over = in(mouseX, mouseY, x + 1, ty, SIDE - 1, TAB);
			if (i == tab) {
				g.fill(x + 1, ty, x + SIDE, ty + TAB, MID);
			}
			g.text(font, TABS[i], x + 10, ty + 3, i == tab || over ? WHITE : SUB, true);
		}
		int a = x + SIDE + 10;
		int right = x + W - 10;
		int hover = colorsOpen ? COLOR_ROW : dragging != null ? options.indexOf(dragging) : optionAt(mouseX, mouseY);
		for (int i = 0; i < options.size(); i++) {
			Option option = options.get(i);
			int oy = optionY(i);
			if (i == hover) {
				g.fill(x + SIDE + 5, oy - 4, x + W - 5, oy - 4 + step() - 1, 0x12FFFFFF);
			}
			g.text(font, option.name(), a, oy, WHITE, true);
			switch (option) {
				case Toggle t -> {
					boolean on = t.get().getAsBoolean();
					g.fill(right - 18, oy - 1, right, oy + 9, MID);
					g.outline(right - 18, oy - 1, 18, 10, EDGE);
					g.fill(on ? right - 9 : right - 17, oy, on ? right - 1 : right - 9, oy + 8, on ? ON : OFF);
				}
				case Slider s -> {
					int value = s.get().getAsInt();
					int sx = sliderX();
					int at = sx + Math.round(SLIDER * (value - s.min()) / (float) (s.max() - s.min()));
					g.fill(sx, oy + 3, sx + SLIDER, oy + 5, EDGE);
					g.fill(sx, oy + 3, at, oy + 5, SUB);
					g.fill(at - 2, oy, at + 2, oy + 8, WHITE);
					String text = value + "%";
					g.text(font, text, right - font.width(text), oy, SUB, true);
				}
				case Choice c -> {
					int dx = dropX();
					box(g, dx, oy - 3, 104, 14, i == hover && mouseX >= dx);
					g.centeredText(font, c.values()[c.get().getAsInt()], dx + 52, oy, WHITE);
				}
				case Color c -> {
					int dx = dropX();
					box(g, dx, oy - 3, 104, 14, false);
					g.fill(dx + 4, oy + 1, dx + 10, oy + 7, 0xFF000000 | Config.get().borderRgb());
					g.text(font, custom ? CUSTOM : colorName(), dx + 14, oy, WHITE, true);
					for (int k = 0; k < 4; k++) {
						g.fill(dx + 93 + k, oy + 2 + k, dx + 100 - k, oy + 3 + k, SUB);
					}
				}
			}
		}
		boolean example = tab == PANELS || tab == MOBS;
		int line = tab == PANELS ? y + 127 : example ? y + 113 : y + 150;
		int help = W - SIDE - 20;
		g.fill(x + SIDE + 1, line, x + W - 1, line + 1, EDGE);
		if (example) {
			// a sinistra l'animazione, a destra la spiegazione
			int bw = 126;
			g.fill(a, line + 6, a + bw, line + 85, 0xFF24272C);
			if (tab == PANELS) {
				PanelBlur.draw(g, 1, a, line + 6, a + bw, line + 85);
			}
			long time = System.currentTimeMillis();
			if (tab == MOBS) {
				DamageNumbers.example(g, font, a + 1, line + 7, bw - 2, 77);
			} else {
				Dock.example(g, a + 1, line + 7, bw - 2, 77, Math.min(100, time - drawn));
			}
			drawn = time;
			g.nextStratum();
			g.outline(a, line + 6, bw, 79, EDGE);
			a += bw + 7;
			help -= bw + 7;
		}
		if (hover >= 0) {
			g.text(font, options.get(hover).name(), a, line + 7, WHITE, true);
			int ly = line + 19;
			for (var part : font.split(Component.literal(options.get(hover).help()), help)) {
				g.text(font, part, a, ly, SUB, true);
				ly += 10;
			}
		}
		for (Button b : buttons) {
			box(g, b.x(), y + H - 24, 72, 16, in(mouseX, mouseY, b.x(), y + H - 24, 72, 16));
			g.centeredText(font, b.name(), b.x() + 36, y + H - 20, WHITE);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (colorsOpen) {
			g.nextStratum();
			int dx = dropX();
			int ly = listY();
			g.fill(dx, ly, dx + 104, ly + COLORS.length * 13 + 2, 0xFF1A1A1E);
			g.outline(dx, ly, 104, COLORS.length * 13 + 2, EDGE);
			for (int i = 0; i < COLORS.length; i++) {
				int cy = ly + 1 + i * 13;
				if (in(mouseX, mouseY, dx, cy, 104, 13)) {
					g.fill(dx + 1, cy, dx + 103, cy + 13, MID);
				}
				if (COLORS[i][1] != null) {
					g.fill(dx + 4, cy + 3, dx + 10, cy + 9, 0xFF000000 | Integer.parseInt(COLORS[i][1], 16));
				} else {
					g.text(font, "#", dx + 4, cy + 3, SUB, true);
				}
				g.text(font, COLORS[i][0], dx + 14, cy + 3, WHITE, true);
			}
		}
	}

	private static final int SLIDER = 104;

	private int sliderX() {
		return x + SIDE + 10 + 82;
	}

	private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean over) {
		g.fill(x, y, x + w, y + h, over ? 0xFF3C3C45 : MID);
		g.outline(x, y, w, h, over ? SUB : EDGE);
	}

	private void slide(double mx) {
		double part = Math.clamp((mx - sliderX()) / SLIDER, 0, 1);
		int value = (int) Math.round((dragging.min() + part * (dragging.max() - dragging.min())) / dragging.step()) * dragging.step();
		dragging.set().accept(Math.clamp(value, dragging.min(), dragging.max()));
	}

	private static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		double mx = event.x();
		double my = event.y();
		if (event.button() != 0) {
			return super.mouseClicked(event, doubled);
		}
		if (colorsOpen) {
			colorsOpen = false;
			int i = (int) Math.floor((my - listY() - 1) / 13);
			if (in(mx, my, dropX(), listY(), 104, COLORS.length * 13 + 2) && i >= 0 && i < COLORS.length) {
				custom = COLORS[i][1] == null;
				if (!custom) {
					Config.get().borderColor = COLORS[i][1];
				}
				click();
				rebuildWidgets();
			}
			return true;
		}
		for (int i = 0; i < TABS.length; i++) {
			if (i != tab && in(mx, my, x + 1, y + 24 + i * TAB, SIDE - 1, TAB)) {
				tab = i;
				click();
				rebuildWidgets();
				return true;
			}
		}
		for (Button b : buttons) {
			if (in(mx, my, b.x(), y + H - 24, 72, 16)) {
				click();
				b.action().run();
				return true;
			}
		}
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		int i = optionAt(mx, my);
		if (i < 0) {
			return false;
		}
		switch (options.get(i)) {
			case Toggle t -> {
				t.set().accept(!t.get().getAsBoolean());
				click();
			}
			case Slider s -> {
				if (mx >= sliderX() - 4 && mx <= sliderX() + SLIDER + 4) {
					dragging = s;
					slide(mx);
				}
			}
			case Choice c -> {
				if (mx >= dropX()) {
					c.set().accept((c.get().getAsInt() + 1) % c.values().length);
					click();
				}
			}
			case Color c -> {
				if (mx >= dropX()) {
					colorsOpen = true;
					click();
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			slide(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		return super.mouseReleased(event);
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
