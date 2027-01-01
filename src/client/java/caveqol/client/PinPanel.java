package caveqol.client;

import java.text.NumberFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Riquadro con la ricetta fissata: cliccando un materiale si apre la sua ricetta. */
public final class PinPanel extends Panel {
	private static final int ROW = 18;
	private static final int INDENT = 12;
	private static final int MIN_WIDTH = 140;
	private static final int ARROW = 0xFFAAAAB6;
	private static final int TREE = 0xFF6A6A78;
	private static final int RED = 0xFFFF5555;

	private static final boolean JEI = FabricLoader.getInstance().isModLoaded("jei");

	private static final Set<String> OPEN = new HashSet<>();
	private String openFor = "";
	private List<PinSolver.Row> rows = List.of();
	private List<PinSolver.Row> all = List.of();
	private int solvedVersion = -1;
	private PinData.Pin solvedPin;
	private boolean solvedMissing;

	private int shown;
	private int scroll;
	/** Prima riga che si vede: scroll, o 0 se entrano tutte. */
	private int from;
	PinPanel() {
		super("pin", SettingsScreen.PIN);
	}

	@Override
	protected Config.Spot spot() {
		return Config.get().pin;
	}

	@Override
	protected void reset() {
	}

	public static void register() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> PinData.reset());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PinData.reset());
		ClientTickEvents.END_CLIENT_TICK.register(PinData::tick);
		ClientReceiveMessageEvents.ALLOW_GAME.register(PinData::onGameMessage);
		// sotto a tutto il resto dell'interfaccia
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "mobs"), MobBars::draw);
		// sotto la chat: i suoi messaggi si leggono sempre
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "pin"), (g, delta) -> {
			// con un menu aperto lo disegna lui, sopra il menu
			if (!Dock.onScreen(Dock.screen())) {
				Dock.draw(g, false);
			}
			DropAlert.draw(g);
			FishBar.draw(g);
			// con un menu aperto finirebbe sotto
			if (!(Dock.screen() instanceof AbstractContainerScreen<?>) && !(Dock.screen() instanceof SettingsScreen) && !(Dock.screen() instanceof LayoutScreen)) {
				Compass.draw(g, false);
			}
			g.nextStratum();
		});
		HealthHud.register();
		DialogueBox.register();
		// la scoreboard diventa riquadri (BoardPanel)
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, vanilla -> (g, delta) -> {
			if (!BoardPanel.hidesSidebar()) {
				vanilla.extractRenderState(g, delta);
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen) {
				// la chat aperta la disegna la sua schermata: i riquadri vanno prima
				ScreenEvents.beforeExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
					Dock.draw(g, true);
					g.nextStratum();
				});
			}
			// negli altri menu li disegna ScreenMixin, sotto alle descrizioni degli oggetti
		});
	}

	/** In un menu del gioco o di JEI (ScreenMixin). */
	public static void drawInMenu(net.minecraft.client.gui.screens.Screen screen, GuiGraphicsExtractor g) {
		if (Dock.onScreen(screen) && !(screen instanceof ChatScreen) && !(screen instanceof SettingsScreen) && !(screen instanceof LayoutScreen) && !(screen instanceof MoveScreen)) {
			g.nextStratum();
			Dock.draw(g, true);
		}
	}

	/** Nelle impostazioni, senza un pin, si vede un esempio. */
	@Override
	protected boolean measure(Font font, boolean settings) {
		PinData.Pin pin = PinData.pin() == null && settings ? PinData.example() : PinData.pin();
		if (pin == null) {
			return false;
		}
		if (!pin.id.equals(openFor)) {
			openFor = pin.id;
			OPEN.clear();
			scroll = 0;
			solvedVersion = -1;
		}
		Config config = Config.get();
		if (solvedVersion != PinData.version() || solvedPin != pin || solvedMissing != config.onlyMissing) {
			solvedVersion = PinData.version();
			solvedPin = pin;
			solvedMissing = config.onlyMissing;
			boolean example = pin == PinData.example();
			all = PinSolver.solve(pin, OPEN, example ? PinData::exampleHave : PinData::have);
			rows = config.onlyMissing ? all.stream().filter(r -> !r.done()).toList() : all;
		}
		w = Math.max(MIN_WIDTH, 24 + font.width(pin.title) + 8);
		if (pin.note != null) {
			w = Math.max(w, 4 + font.width(pin.note) + 8);
		}
		for (PinSolver.Row r : rows) {
			int left = 4 + r.depth() * INDENT + 28;
			w = Math.max(w, left + font.width(name(r.key())) + 10 + font.width(count(r)) + 5);
			if (r.lock() != null) {
				w = Math.max(w, left + font.width(r.lock()) + 5);
			}
		}
		int top = HEAD + (pin.note != null ? 11 : 0);
		int full = top + rowsHeight(0, rows.size());
		shown = rows.size();
		h = full;
		from = 0;
		if (room == Integer.MAX_VALUE) {
			return true;
		}
		// quello che non entra nello schermo si scorre con la rotella
		scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() - 1));
		int space = Math.max(room - top, 3 * ROW);
		while (scroll > 0 && rowsHeight(scroll - 1, rows.size()) <= space) {
			scroll--;
		}
		from = scroll;
		shown = 0;
		while (scroll + shown < rows.size() && rowsHeight(scroll, scroll + shown + 1) <= space) {
			shown++;
		}
		h = top + rowsHeight(scroll, scroll + shown);
		return true;
	}

	private static int rowHeight(PinSolver.Row r) {
		return r.lock() != null ? ROW + 10 : ROW;
	}

	private int rowsHeight(int from, int to) {
		int sum = 0;
		for (int i = from; i < to; i++) {
			sum += rowHeight(rows.get(i));
		}
		return sum;
	}

	private static ItemStack stack(String key) {
		return key.startsWith("#") ? PinData.exampleItem(key) : PinData.item(key);
	}

	private static Component name(String key) {
		ItemStack s = stack(key);
		return s.isEmpty() ? Component.literal(key) : s.getHoverName();
	}

	private static String count(PinSolver.Row r) {
		NumberFormat f = NumberFormat.getIntegerInstance(Locale.US);
		return f.format(r.have()) + "/" + f.format(r.need());
	}

	/** Riga sotto il mouse, o -1. */
	private int hoveredRow() {
		int top = HEAD + (solvedPin.note != null ? 11 : 0) - 1;
		for (int i = from; i < from + shown; i++) {
			int bottom = top + rowHeight(rows.get(i));
			if (my >= top && my < bottom) {
				return i;
			}
			top = bottom;
		}
		return -1;
	}

	@Override
	protected void content(GuiGraphicsExtractor g, Font font, int line) {
		PinData.Pin pin = solvedPin;
		int hover = over ? hoveredRow() : -1;
		if (!pin.icon.isEmpty()) {
			g.item(pin.icon, 4, 3);
		}
		g.text(font, pin.title, 24, 7, WHITE, true);
		Look.fill(g, 4, 21, w - 4, 22, line);
		int yy = HEAD - 1;
		if (pin.note != null) {
			g.text(font, pin.note, 6, yy + 1, WHITE, true);
			yy += 11;
		}
		for (int i = from; i < from + shown; i++) {
			PinSolver.Row r = rows.get(i);
			int rh = rowHeight(r);
			int xx = 4 + r.depth() * INDENT;
			int cy = yy + 8;
			if (i == hover && r.arrow()) {
				Look.fill(g, 1, yy - 1, w - 1, yy + rh - 1, 0x28FFFFFF);
			}
			// linee dalla freccia della ricetta aperta ai suoi materiali
			for (int l = 1; l <= r.depth(); l++) {
				int lx = 4 + l * INDENT - 9;
				boolean more = more(i, l);
				if (l == r.depth()) {
					Look.fill(g, lx, yy - 1, lx + 1, more ? yy + rh - 1 : cy + 1, TREE);
					Look.fill(g, lx + 1, cy, r.arrow() ? xx + 1 : xx + 8, cy + 1, TREE);
				} else if (more) {
					Look.fill(g, lx, yy - 1, lx + 1, yy + rh - 1, TREE);
				}
			}
			if (r.arrow()) {
				boolean children = i + 1 < rows.size() && rows.get(i + 1).depth() > r.depth();
				if (r.open() && children) {
					Look.fill(g, xx + 3, cy + 4, xx + 4, yy + rh - 1, TREE);
				}
				for (int k = 0; k < 4; k++) {
					if (r.open()) {
						Look.fill(g, xx + k, cy - 1 + k, xx + 7 - k, cy + k, ARROW);
					} else {
						Look.fill(g, xx + 2 + k, cy - 3 + k, xx + 3 + k, cy + 4 - k, ARROW);
					}
				}
			}
			ItemStack stack = stack(r.key());
			if (!stack.isEmpty()) {
				g.item(stack, xx + 9, yy);
			}
			g.text(font, name(r.key()), xx + 28, yy + 4, WHITE, true);
			String count = count(r);
			g.text(font, count, w - 5 - font.width(count), yy + 4, r.done() ? GREEN : RED, true);
			if (r.lock() != null) {
				g.text(font, r.lock(), xx + 28, yy + 15, WHITE, true);
			}
			yy += rh;
		}
		if (shown < rows.size()) {
			int top = HEAD;
			int size = h - top - 3;
			int bar = top + size * from / rows.size();
			Look.fill(g, w - 3, bar, w - 1, bar + Math.max(6, size * shown / rows.size()), ARROW);
		}
	}

	/** C'è ancora un materiale della stessa ricetta aperta (livello l) dopo la riga i? */
	private boolean more(int i, int l) {
		for (int j = i + 1; j < rows.size(); j++) {
			int depth = rows.get(j).depth();
			if (depth == l) {
				return true;
			}
			if (depth < l) {
				return false;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------- mouse

	@Override
	protected void clicked(int button) {
		if (button == 0) {
			toggle(hoveredRow());
		} else if (button == 1) {
			openRecipe();
		}
	}

	/** Clic destro: la ricetta dell'oggetto (sul titolo quella fissata, o il menu del nodo). */
	private void openRecipe() {
		PinData.Pin pin = solvedPin;
		if (pin == PinData.example()) {
			return;
		}
		int row = hoveredRow();
		ItemStack stack;
		String recipe;
		if (row >= 0) {
			recipe = rows.get(row).key();
			stack = stack(recipe);
		} else if (pin.id.startsWith("recipe:")) {
			recipe = pin.id.substring("recipe:".length());
			stack = pin.icon;
		} else {
			// nodo della Heart of the Cave: /pin apre il suo menu
			command("pin");
			return;
		}
		if (JEI && JeiLink.show(stack)) {
			return;
		}
		if (row < 0 || pin.recipes.containsKey(recipe)) {
			command("viewrecipe " + recipe);
		}
	}

	@Override
	protected boolean scrolled(double amount) {
		if (shown >= rows.size()) {
			return false;
		}
		scroll = Math.max(0, scroll - (int) Math.signum(amount));
		return true;
	}

	private void toggle(int row) {
		if (row < 0 || !rows.get(row).arrow()) {
			return;
		}
		String path = rows.get(row).path();
		if (!OPEN.remove(path)) {
			OPEN.add(path);
		}
		solvedVersion = -1;
	}
}
