package caveqol.client;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * La finestrella dei pulsanti dell'inventario (InventoryTabs). Comando: ricerca per nome, comando e altri nomi, con la
 * sua icona già pronta; un comando qualsiasi si scrive a mano. Icona: tutte quelle del resource pack, lette dal pack stesso, e gli oggetti vanilla.
 * I comandi con nome e icona li manda il server (qol_buttons.sk), gli altri arrivano dall'elenco dei comandi del gioco.
 */
final class TabPicker {
	private record Command(String command, String name, String item, String key, String words) {
	}

	private record Icon(String item, String key, String name, ItemStack stack) {
	}

	private static final int W = 158;
	private static final int H = 186;
	private static final int ROW = 21;
	private static final int ROWS = 6;
	private static final int COLS = 7;
	private static final int CELL = 20;
	private static final int LINES = 5;
	private static final int BACK = 0xFF1A1A1E;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GREY = 0xFFAAAAAA;
	private static final int WHITE = 0xFFFFFFFF;

	private static final List<Command> COMMANDS = new ArrayList<>();
	private static boolean asked;
	private static List<Icon> icons;

	private static int slot = -1;
	/** Il pulsante che si cambia; null = uno nuovo. */
	private static InventoryTabs.Tab tab;
	private static boolean icon;
	private static EditBox box;
	private static String shown = "";
	private static List<Command> found = List.of();
	private static List<Icon> grid = List.of();
	private static int scroll;
	private static boolean bar;
	private static int x;
	private static int y;

	private TabPicker() {
	}

	static boolean open() {
		return slot >= 0;
	}

	static int slot() {
		return slot;
	}

	static void close() {
		slot = -1;
		tab = null;
		box = null;
		bar = false;
	}

	static void create(int at) {
		close();
		slot = at;
		page(false);
	}

	static void change(InventoryTabs.Tab t) {
		close();
		slot = t.slot;
		tab = t;
		page(true);
	}

	private static void page(boolean icons) {
		icon = icons;
		scroll = 0;
		Look.begin(1);
		box = new EditBox(Look.font(), 0, 0, W - 32, 9, Component.literal("Search"));
		box.setBordered(false);
		box.setMaxLength(100);
		box.setFocused(true);
		if (!asked) {
			asked = true;
			Minecraft.getInstance().getConnection().sendCommand("cavepin btns");
		}
		search();
	}

	// ------------------------------------------------------------------ dati

	/** "begin" svuota l'elenco, "comando|nome|oggetto|icona|altri nomi" lo riempie. */
	static void handle(String rest) {
		if (rest.equals("begin")) {
			COMMANDS.clear();
			asked = true;
			icons = null;
			return;
		}
		String[] p = rest.split("\\|", -1);
		if (p.length >= 5) {
			COMMANDS.add(new Command(p[0], p[1], p[2], p[3], p[4]));
		} else if (rest.equals("end") && open()) {
			search();
		}
	}

	/** Altro server o altro ingresso: l'elenco si richiede. */
	static void reset() {
		asked = false;
		COMMANDS.clear();
		icons = null;
	}

	static ItemStack stack(String item, String key) {
		Identifier id = Identifier.tryParse(item == null ? "" : item);
		Item of = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
		if (of == Items.AIR) {
			of = Items.COMMAND_BLOCK;
		}
		return key == null || key.isEmpty() ? new ItemStack(of) : PinData.model(of, key);
	}

	private static boolean allowed(String command) {
		return Minecraft.getInstance().getConnection().getCommands().getRoot().getChild(command) != null;
	}

	/** Quanto un comando somiglia a quello che si cerca: più basso = prima, -1 = no. */
	private static int score(Command c, String q) {
		String name = c.name.toLowerCase(Locale.ROOT);
		if (name.startsWith(q) || c.command.startsWith(q)) {
			return 0;
		}
		if (name.contains(" " + q)) {
			return 1;
		}
		for (String word : c.words.split(" ")) {
			if (word.startsWith(q)) {
				return 2;
			}
		}
		return q.length() > 1 && (name.contains(q) || c.command.contains(q)) ? 3 : -1;
	}

	private static String typed() {
		String q = box.getValue().trim();
		while (q.startsWith("/")) {
			q = q.substring(1);
		}
		return q;
	}

	private static void search() {
		shown = box.getValue();
		scroll = 0;
		if (icon) {
			String q = shown.trim().toLowerCase(Locale.ROOT);
			grid = icons().stream().filter(i -> q.isEmpty() || i.name.toLowerCase(Locale.ROOT).contains(q)).toList();
			return;
		}
		String q = typed().toLowerCase(Locale.ROOT);
		List<Command> out = new ArrayList<>();
		if (q.isEmpty()) {
			COMMANDS.stream().filter(c -> allowed(c.command)).forEach(out::add);
			found = out;
			return;
		}
		int space = q.indexOf(' ');
		String head = space < 0 ? q : q.substring(0, space);
		if (space > 0) {
			// "pv 2": il comando che si conosce, con quello che segue
			for (Command c : COMMANDS) {
				if (c.command.equals(head) || List.of(c.words.split(" ")).contains(head)) {
					String more = typed().substring(space + 1);
					out.add(new Command(c.command + " " + more, c.name + " " + more, c.item, c.key, ""));
				}
			}
			found = out;
			return;
		}
		COMMANDS.stream().filter(c -> allowed(c.command) && score(c, q) >= 0).sorted(Comparator.comparingInt(c -> score(c, q))).forEach(out::add);
		Minecraft.getInstance().getConnection().getCommands().getRoot().getChildren().stream().map(n -> n.getName())
				.filter(n -> n.contains(q) && !n.contains(":") && !n.equals("cavepin") && !n.equals("skriptjei"))
				.filter(n -> COMMANDS.stream().noneMatch(c -> c.command.equals(n) || List.of(c.words.split(" ")).contains(n)))
				.sorted(Comparator.comparing((String n) -> !n.startsWith(q)).thenComparing(n -> n)).forEach(n -> out.add(new Command(n, nice(n), "command_block", "", "")));
		found = out;
	}

	private static String nice(String key) {
		StringBuilder out = new StringBuilder();
		for (String word : key.split("[_ ]+")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	/** Prima le icone dei comandi, poi quelle del pack, poi gli oggetti vanilla. */
	private static List<Icon> icons() {
		if (icons != null) {
			return icons;
		}
		Map<String, Icon> out = new LinkedHashMap<>();
		for (Command c : COMMANDS) {
			out.putIfAbsent(c.key.isEmpty() ? c.item : c.key, new Icon(c.item, c.key, c.name, stack(c.item, c.key)));
		}
		Map<String, Icon> pack = new java.util.TreeMap<>();
		Minecraft.getInstance().getResourceManager().listResources("items", id -> id.getNamespace().equals("minecraft") && id.getPath().endsWith(".json")).forEach((id, resource) -> {
			try (Reader in = resource.openAsReader()) {
				String item = id.getPath().substring(6, id.getPath().length() - 5);
				for (String key : keys(JsonParser.parseReader(in).getAsJsonObject().get("model"))) {
					pack.put(key, new Icon(item, key, nice(key.replaceFirst("^(menu|guide|stat|cos|opt|weather|item)_", "")), stack(item, key)));
				}
			} catch (Exception e) {
				CaveQol.LOGGER.warn("Icone di {} non lette", id, e);
			}
		});
		pack.forEach(out::putIfAbsent);
		for (Item item : BuiltInRegistries.ITEM) {
			String id = BuiltInRegistries.ITEM.getKey(item).getPath();
			if (item != Items.AIR) {
				out.putIfAbsent(id, new Icon(id, "", nice(id), new ItemStack(item)));
			}
		}
		icons = List.copyOf(out.values());
		return icons;
	}

	/** Le chiavi di un oggetto del pack che sono un disegno intero: non i segni, le caselle dei menu e i pezzi combinati. */
	private static List<String> keys(JsonElement model) {
		List<String> out = new ArrayList<>();
		if (model == null || !model.isJsonObject() || !custom(model.getAsJsonObject())) {
			return out;
		}
		for (JsonElement c : model.getAsJsonObject().getAsJsonArray("cases")) {
			JsonObject one = c.getAsJsonObject();
			JsonElement when = one.get("when");
			String key = when instanceof JsonArray list ? list.get(0).getAsString() : when.getAsString();
			JsonObject inside = one.getAsJsonObject("model");
			boolean plain = !inside.get("type").getAsString().endsWith("composite") && !custom(inside);
			if (plain && key.matches("[a-z0-9_]+") && !key.matches("menu_filler|menu_band_.*|pane_.*|reforge_hint_.*|ps_.*|mob_head_.*|lake_mob_.*|.*_on|.*_off|.*_plus|.*_cast|toggle.*")) {
				out.add(key);
			}
		}
		return out;
	}

	private static boolean custom(JsonObject model) {
		return model.has("property") && model.get("property").getAsString().endsWith("custom_model_data") && model.has("cases");
	}

	// ------------------------------------------------------------------ scelte

	private static void take(Command c) {
		if (tab == null) {
			tab = new InventoryTabs.Tab();
			tab.slot = slot;
			Config.get().invButtons.add(tab);
		}
		tab.command = c.command;
		tab.name = c.name;
		tab.item = c.item;
		tab.key = c.key;
		Config.save();
		InventoryTabs.click();
	}

	private static void custom() {
		// si scrive dopo la barra: senza, il testo è solo una ricerca
		if (typed().isEmpty() || !box.getValue().trim().startsWith("/")) {
			box.setValue("/" + typed());
			box.moveCursorToEnd(false);
			InventoryTabs.click();
			return;
		}
		if (!found.isEmpty() && found.getFirst().command.equals(typed())) {
			take(found.getFirst());
			close();
			return;
		}
		take(new Command(typed(), nice(typed()), "command_block", "", ""));
		// un comando scritto a mano non ha un'icona sua: si sceglie subito
		page(true);
	}

	// ------------------------------------------------------------------ mouse e tasti

	private static boolean in(int ax, int ay, int w, int h) {
		double mx = Dock.mouseX() - x;
		double my = Dock.mouseY() - y;
		return mx >= ax && mx < ax + w && my >= ay && my < ay + h;
	}

	private static int top() {
		return icon ? 63 : 34;
	}

	private static int lines() {
		return icon ? LINES : ROWS;
	}

	private static int line() {
		return icon ? CELL : ROW;
	}

	private static int total() {
		return icon ? (grid.size() + COLS - 1) / COLS : found.size();
	}

	private static int max() {
		return Math.max(0, total() - lines());
	}

	/** Riga o casella sotto al mouse, -1 = nessuna. */
	private static int over() {
		if (!in(6, top(), icon ? COLS * CELL : W - 17, lines() * line())) {
			return -1;
		}
		int row = (int) ((Dock.mouseY() - y - top()) / line()) + scroll;
		int i = icon ? row * COLS + (int) ((Dock.mouseX() - x - 6) / CELL) : row;
		return i < (icon ? grid.size() : found.size()) ? i : -1;
	}

	static void click(int button) {
		if (!in(0, 0, W, H)) {
			close();
			return;
		}
		if (button != 0) {
			return;
		}
		int i = over();
		if (i >= 0 && icon) {
			tab.item = grid.get(i).item;
			tab.key = grid.get(i).key;
			Config.save();
			InventoryTabs.click();
		} else if (i >= 0) {
			take(found.get(i));
			close();
		} else if (in(W - 11, top(), 8, lines() * line())) {
			bar = true;
		} else if (!icon && in(6, H - 18, W - 12, 13)) {
			custom();
		} else if (icon && in(6, H - 18, 92, 13)) {
			InventoryTabs.click();
			page(false);
		} else if (icon && in(101, H - 18, W - 107, 13)) {
			InventoryTabs.click();
			Config.get().invButtons.remove(tab);
			Config.save();
			close();
		}
	}

	static boolean scroll(double amount) {
		scroll = Math.clamp(scroll - (int) Math.signum(amount), 0, max());
		return true;
	}

	static void key(KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE) {
			close();
			return;
		}
		if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
			if (!icon && !typed().isEmpty()) {
				if (found.isEmpty()) {
					box.setValue("/" + typed());
					custom();
				} else {
					take(found.getFirst());
					close();
				}
			} else if (icon) {
				close();
			}
			return;
		}
		box.keyPressed(event);
	}

	static void typed(CharacterEvent event) {
		box.charTyped(event);
	}

	// ------------------------------------------------------------------ disegno

	static void draw(GuiGraphicsExtractor g, int[] inventory) {
		Minecraft mc = Minecraft.getInstance();
		int sw = mc.getWindow().getGuiScaledWidth();
		int sh = mc.getWindow().getGuiScaledHeight();
		// accanto all'inventario, a metà altezza: così non copre nessuna linguetta
		x = inventory[0] + inventory[2] + 4;
		if (x + W > sw - 4) {
			x = Math.max(4, inventory[0] - W - 4);
		}
		y = Math.clamp(inventory[1] + (inventory[3] - H) / 2, 4, Math.max(4, sh - H - 4));
		if (!box.getValue().equals(shown)) {
			search();
		}
		if (bar) {
			if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().handle(), 0) == 0) {
				bar = false;
			} else {
				int size = size();
				scroll = Math.clamp(Math.round((Dock.mouseY() - y - top() - size / 2f) / Math.max(1, lines() * line() - size) * max()), 0, max());
			}
		}
		scroll = Math.clamp(scroll, 0, max());
		g.nextStratum();
		Look.begin(1);
		Font font = Look.font();
		Look.box(g, x, y, W, H, BACK, EDGE);
		g.nextStratum();
		g.text(font, icon ? "Change Button" : tab == null ? "New Button" : "Change Command", x + 7, y + 6, WHITE, false);
		int field = icon ? 45 : 17;
		if (icon) {
			InventoryTabs.Tab t = tab;
			Look.box(g, x + 6, y + 18, 22, 22, 0xFF101014, EDGE);
			g.nextStratum();
			g.item(t.icon(), x + 9, y + 21);
			g.text(font, font.plainSubstrByWidth(t.name, W - 42), x + 33, y + 20, WHITE, false);
			g.text(font, font.plainSubstrByWidth("/" + t.command, W - 42), x + 33, y + 31, 0xFF55FF55 == Look.color(0xFF55FF55) ? 0xFF6CC349 : Look.color(0xFF55FF55), false);
		}
		Look.box(g, x + 6, y + field, W - 12, 14, 0xFF101014, 0xFF5C5C68);
		g.nextStratum();
		glass(g, x + 10, y + field + 4);
		box.setX(x + 20);
		box.setY(y + field + 3);
		if (box.getValue().isEmpty()) {
			g.text(font, icon ? "Search icons..." : "Search or type /...", x + 28, y + field + 3, Look.color(0xFF787882), false);
		}
		box.extractRenderState(g, (int) Dock.mouseX(), (int) Dock.mouseY(), 0);
		int over = over();
		if (icon) {
			drawIcons(g, over);
		} else {
			drawCommands(g, font, over);
		}
		if (max() > 0) {
			int size = size();
			Look.scroll(g, x + W - 9, y + top(), 4, lines() * line(), y + top() + Math.round((lines() * line() - size) * (scroll / (float) max())), size, bar || in(W - 11, top(), 8, lines() * line()));
		}
		if (icon) {
			wide(g, font, 6, 92, "Change Command", WHITE);
			wide(g, font, 101, W - 107, "Remove", 0xFFFF7272);
			if (over >= 0) {
				g.setTooltipForNextFrame(mc.font, List.of(Component.literal(grid.get(over).name).getVisualOrderText()), (int) Dock.mouseX(), (int) Dock.mouseY());
			}
		} else {
			String q = box.getValue().trim().startsWith("/") ? typed() : "";
			wide(g, font, 6, W - 12, q.isEmpty() ? "Custom Command..." : font.plainSubstrByWidth("Use /" + q, W - 20), WHITE);
		}
	}

	private static int size() {
		return Math.max(10, lines() * line() * lines() / Math.max(1, total()));
	}

	private static void wide(GuiGraphicsExtractor g, Font font, int ax, int w, String text, int color) {
		Look.button(g, x + ax, y + H - 19, w, 14, in(ax, H - 19, w, 14));
		g.nextStratum();
		g.text(font, text, x + ax + (w - font.width(text) + 1) / 2, y + H - (Look.ore() ? 17 : 16), color, false);
	}

	private static void drawCommands(GuiGraphicsExtractor g, Font font, int over) {
		if (found.isEmpty()) {
			String text = COMMANDS.isEmpty() && typed().isEmpty() ? "Loading..." : "No command found";
			g.text(font, text, x + (W - font.width(text)) / 2, y + top() + 20, GREY, false);
		}
		int w = W - (max() > 0 ? 17 : 12);
		for (int i = 0; i < ROWS && i + scroll < found.size(); i++) {
			Command c = found.get(i + scroll);
			int ry = y + top() + i * ROW;
			if (i + scroll == over || !typed().isEmpty() && over < 0 && i + scroll == 0) {
				Look.row(g, x + 6, ry, w, ROW - 1, 0xFF383C4A);
				g.nextStratum();
			}
			g.item(stack(c.item, c.key), x + 8, ry + 2);
			g.text(font, font.plainSubstrByWidth(c.name, w - 26), x + 29, ry + 2, WHITE, false);
			g.text(font, font.plainSubstrByWidth("/" + c.command, w - 26), x + 29, ry + 11, 0xFF6CC349, false);
		}
	}

	private static void drawIcons(GuiGraphicsExtractor g, int over) {
		if (grid.isEmpty()) {
			String text = "No icon found";
			g.text(Look.font(), text, x + (W - Look.font().width(text)) / 2, y + top() + 20, GREY, false);
		}
		for (int i = 0; i < LINES * COLS; i++) {
			int n = i + scroll * COLS;
			if (n >= grid.size()) {
				break;
			}
			Icon one = grid.get(n);
			int cx = x + 6 + i % COLS * CELL;
			int cy = y + top() + i / COLS * CELL;
			boolean mine = one.item.equals(tab.item) && one.key.equals(tab.key == null ? "" : tab.key);
			if (mine || n == over) {
				Look.box(g, cx, cy, CELL, CELL, n == over ? 0xFF383C4A : 0xFF101014, mine ? Look.chosen(0xFF6CC349) : 0xFF5C5C68);
				g.nextStratum();
			}
			g.item(one.stack, cx + 2, cy + 2);
		}
	}

	private static void glass(GuiGraphicsExtractor g, int gx, int gy) {
		int[][] dots = {{1, 0}, {2, 0}, {0, 1}, {3, 1}, {0, 2}, {3, 2}, {1, 3}, {2, 3}, {4, 4}, {5, 5}};
		for (int[] d : dots) {
			g.fill(gx + d[0], gy + d[1], gx + d[0] + 1, gy + d[1] + 1, GREY);
		}
	}
}
