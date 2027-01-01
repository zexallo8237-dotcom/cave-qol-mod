package caveqol.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;

/** Il pin come lo manda il server (qol.sk): messaggi nascosti che iniziano con MARKER. */
public final class PinData {
	private static final String MARKER = "§§caveqol ";
	private static final String COMMAND = "cavepin";
	private static final int REQUEST_TIMEOUT_TICKS = 200;

	/** Un materiale e quanti ne servono. */
	public record Need(String key, long amount) {
	}

	/** Ricetta che dà un oggetto; lock = requisito, vuoto se sbloccata. */
	public record Recipe(int amount, List<Need> needs, Component lock) {
	}

	/** Un pin completo. id cambia quando cambia il pin. */
	public static final class Pin {
		public String id = "";
		public Component title = Component.empty();
		public Component note;
		public ItemStack icon = ItemStack.EMPTY;
		public List<Need> root = List.of();
		public final Map<String, Recipe> recipes = new HashMap<>();
	}

	private static final Map<String, ItemStack> ITEMS = new HashMap<>();
	private static Map<String, Long> have = Map.of();
	private static Pin pin;
	private static Pin incoming;
	private static Pin example;
	private static int ticks;
	private static boolean synced;
	/** Ultime scelte mandate al server (qolOpts in qol_panels.sk). */
	private static String options;
	private static int wait;
	/** Cresce a ogni cambiamento: PinPanel ricalcola solo allora. */
	private static int version;

	private PinData() {
	}

	public static Pin pin() {
		return pin;
	}

	public static int version() {
		return version;
	}

	public static long have(String key) {
		return have.getOrDefault(key, 0L);
	}

	static Item vanilla(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	/** Oggetto con la nostra icona del resource pack (come withModel in items.sk); senza pack si vede quello vanilla. */
	static ItemStack model(Item vanilla, String key) {
		ItemStack stack = new ItemStack(vanilla);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(key), List.of()));
		// luccicano sempre: le nostre icone d'oro diventavano rosa
		if (stack.is(Items.EXPERIENCE_BOTTLE) || stack.is(Items.NETHER_STAR)) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
		}
		return stack;
	}

	static ItemStack named(ItemStack stack, String name) {
		stack.set(DataComponents.ITEM_NAME, Component.literal(name));
		return stack;
	}

	public static ItemStack item(String key) {
		return ITEMS.getOrDefault(key, ItemStack.EMPTY);
	}

	public static void reset() {
		ITEMS.clear();
		have = Map.of();
		pin = null;
		incoming = null;
		ticks = 0;
		synced = false;
		options = null;
		TreeData.resetAll();
		Panel.resetAll();
		DropAlert.reset();
		FishBar.reset();
		DialogueBox.reset();
		TabPicker.reset();
		Compass.reset();
		CaveMap.reset();
		MobBars.reset();
		DamageNumbers.reset();
		version++;
	}

	/** Appena il server ha mandato i comandi e conosce /cavepin, chiede il pin. */
	public static void tick(Minecraft mc) {
		ClientPacketListener connection = mc.getConnection();
		if (mc.player == null || connection == null) {
			return;
		}
		if (!synced) {
			if (ticks++ > REQUEST_TIMEOUT_TICKS || connection.getCommands().getRoot().getChild(COMMAND) == null) {
				return;
			}
			synced = true;
			connection.sendCommand(COMMAND + " sync");
		}
		DialogueBox.tick(mc);
		String now = options();
		// dopo un cambio aspetta un momento: trascinando un interruttore non parte un comando a ogni clic
		if (now.equals(options)) {
			wait = 0;
		} else if (options == null || ++wait > 10) {
			wait = 0;
			options = now;
			connection.sendCommand(COMMAND + " opts " + now);
		}
		TreeData.tick();
	}

	/** Tutte le scelte in un comando solo: il server espelle chi ne manda troppi, e anche chi supera 256 caratteri (ora al massimo 255). v = versione: le funzioni che questa mod ha sempre (qolOpts). */
	private static String options() {
		Config c = Config.get();
		return "pin=" + (c.pin.show && !c.keepInScoreboard ? "hide" : "show") + ",hotc=" + on(c.fullHotc)
				+ ",comms=" + quests(c.commissions, c.commissionsInScoreboard) + ",guild=" + quests(c.guildQuests, c.guildInScoreboard)
				+ ",sack=" + on(c.guildSack.show) + ",coll=" + on(c.collections.show) + ",goals=" + on(c.goals.show) + ",nav=" + on(c.compass != 2) + ",timers=" + on(c.timers.show) + ",bonus=" + on(c.bonuses.show) + ",session=" + on(c.session.show) + ",gtree=" + on(c.fullGuildTree) + ",lib=" + on(c.fullLibrary) + ",dmg=" + on(c.damageNumbers) + ",mobs=" + on(c.mobModels && c.mobSpawns) + ",kills=" + on(c.mobModels && c.mobKills) + ",trails=" + on(c.trails) + ",fish=" + on(c.fishBar) + ",v=57,m=" + on(c.fullMenu) + ",dl=" + on(c.dialogues) + ",roll=" + on(c.roll != 3) + ",ench=" + on(c.fullEnchants) + ",stats=" + on(c.fullStats) + ",aqua=" + on(c.fullAquarium) + ",map=" + on(c.travelMap) + ",mini=" + on(c.miniMap.show) + ",claude=" + on(c.claude.show) + ",board=" + on(c.boardPanels) + ",pet=" + on(c.pet.show) + ",obj=" + on(c.objectives.show) + ",bfx=" + on(c.bossFx);
	}

	private static String on(boolean on) {
		return on ? "1" : "0";
	}

	/** on = tolte dalla scoreboard, keep = anche lì */
	private static String quests(Config.Spot spot, boolean keep) {
		return !spot.show ? "off" : keep ? "keep" : "on";
	}

	/** @return false se il messaggio è nostro e va tolto dalla chat */
	public static boolean onGameMessage(Component message, boolean overlay) {
		if (overlay) {
			return true;
		}
		String text = message.getString();
		if (!text.startsWith(MARKER)) {
			return true;
		}
		try {
			handle(text.substring(MARKER.length()));
		} catch (Exception e) {
			CaveQol.LOGGER.error("Riga non valida dal server: {}", text, e);
		}
		return false;
	}

	private static void handle(String line) throws Exception {
		String[] head = line.split(" ", 2);
		String rest = head.length > 1 ? head[1] : "";
		if (incoming == null && List.of("title", "icon", "note", "root", "rec", "end").contains(head[0])) {
			return;
		}
		switch (head[0]) {
			case "resync" -> {
				ITEMS.clear();
				options = null;
				Minecraft.getInstance().getConnection().sendCommand(COMMAND + " sync");
			}
			case "hotc" -> TreeData.HOTC.handle(rest);
			case "tide" -> TreeData.TIDE.handle(rest);
			case "gtree" -> TreeData.GUILD.handle(rest);
			case "lib" -> TreeData.LIBRARY.handle(rest);
			case "ench" -> TreeData.ENCHANTS.handle(rest);
			case "stats" -> StatsScreen.handle(rest);
			case "menu" -> MenuScreen.handle(rest);
			case "aqua" -> AquariumScreen.handle(rest);
			case "claude" -> Panel.CLAUDE.handle(rest);
			case "bot" -> Panel.BOT.handle(rest);
			case "comms" -> Panel.COMMISSIONS.handle(rest);
			case "guild" -> Panel.GUILD.handle(rest);
			case "gsack" -> Panel.SACK.handle(rest);
			case "coll" -> Panel.COLLECTIONS.handle(rest);
			case "goals" -> Panel.GOALS.handle(rest);
			case "mining" -> Panel.MINING.handle(rest);
			case "pet" -> Panel.PET.handle(rest);
			case "party" -> Panel.PARTY.handle(rest);
			case "obj" -> Panel.OBJECTIVES.handle(rest);
			case "show" -> {
				// Pin Pet e Scoreboard Objectives, premuti nei menu del server
				boolean on = rest.endsWith(" on");
				(rest.startsWith("pet") ? Config.get().pet : Config.get().objectives).show = on;
				Config.save();
			}
			case "map" -> CaveMap.handle(rest);
			case "mates" -> CaveMap.handleMates(rest);
			case "nav" -> Compass.handle(rest);
			case "timers" -> Panel.TIMERS.handle(rest);
			case "bonus" -> Panel.BONUSES.handle(rest);
			case "sess" -> Panel.SESSION.handle(rest);
			case "drop" -> DropAlert.handle(rest);
			case "mobs" -> MobBars.handle(rest);
			case "spawn" -> MobSpawn.handle(rest);
			case "move" -> MobMoves.handle(rest);
			case "update" -> Updater.handle(rest);
			case "kill" -> MobKill.handle(rest);
			case "trails" -> Trails.handle(rest);
			case "fx" -> BossFx.handle(rest);
			case "roll" -> RollScreen.handle(rest);
			case "hit" -> DamageNumbers.handle(rest);
			case "fish" -> FishBar.handle(rest);
			case "dlg" -> DialogueBox.handle(rest);
			case "btn" -> TabPicker.handle(rest);
			case "none" -> {
				pin = null;
				incoming = null;
				version++;
			}
			case "begin" -> {
				incoming = new Pin();
				incoming.id = rest;
			}
			case "title" -> incoming.title = legacy(rest);
			case "note" -> incoming.note = legacy(rest);
			case "icon" -> incoming.icon = parseItem(rest);
			case "root" -> incoming.root = needs(rest);
			case "item" -> {
				String[] p = rest.split(" ", 2);
				ITEMS.put(p[0], parseItem(p[1]));
			}
			case "rec" -> {
				String[] halves = rest.split(" \\|\\| ?", 2);
				String[] p = halves[0].split(" ", 3);
				boolean locked = halves.length > 1 && !halves[1].isBlank();
				incoming.recipes.put(p[0], new Recipe(Math.max(1, Integer.parseInt(p[1])), needs(p[2]), locked ? legacy(halves[1]) : null));
			}
			case "end" -> {
				// ricetta: il nome con il colore vero dell'oggetto
				if (incoming.id.startsWith("recipe:") && !incoming.icon.isEmpty()) {
					incoming.title = incoming.icon.getHoverName();
				}
				pin = incoming;
				incoming = null;
				version++;
			}
			case "have" -> {
				Map<String, Long> now = new HashMap<>();
				for (Need n : needs(rest)) {
					now.put(n.key(), n.amount());
				}
				have = now;
				version++;
			}
			default -> CaveQol.LOGGER.warn("Riga sconosciuta dal server: {}", head[0]);
		}
	}

	private static List<Need> needs(String text) {
		List<Need> list = new ArrayList<>();
		for (String part : text.split(",")) {
			int star = part.lastIndexOf('*');
			if (star > 0) {
				list.add(new Need(part.substring(0, star), Long.parseLong(part.substring(star + 1).trim())));
			}
		}
		return List.copyOf(list);
	}

	/** Codici colore con &amp;, anche esadecimali: "&amp;x&amp;B&amp;4&amp;8&amp;C&amp;F&amp;F". */
	static Component legacy(String text) {
		java.util.regex.Matcher m = HEX.matcher(text);
		if (!m.find()) {
			return plain(text);
		}
		net.minecraft.network.chat.MutableComponent out = Component.empty();
		int from = 0;
		Integer color = null;
		do {
			colored(out, text.substring(from, m.start()), color);
			color = Integer.parseInt(m.group().substring(2).replaceAll("[&§]", ""), 16);
			from = m.end();
		} while (m.find());
		colored(out, text.substring(from), color);
		return out;
	}

	private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("[&§][xX](?:[&§][0-9a-fA-F]){6}");

	private static void colored(net.minecraft.network.chat.MutableComponent out, String part, Integer color) {
		if (!part.isEmpty()) {
			out.append(color == null ? plain(part) : plain(part).withColor(color));
		}
	}

	private static net.minecraft.network.chat.MutableComponent plain(String text) {
		return Component.literal(text.replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "§"));
	}

	static ItemStack parseItem(String snbt) throws Exception {
		var registries = Minecraft.getInstance().getConnection().registryAccess();
		return ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(snbt)).getOrThrow();
	}

	/** Pin finto per vedere le impostazioni quando non c'è niente di fissato. */
	public static Pin example() {
		if (example == null) {
			example = new Pin();
			example.id = "example";
			example.title = legacy("&9Example Recipe");
			example.icon = model(Items.IRON_PICKAXE, "iron_pickaxe");
			example.root = List.of(new Need("#ingot", 5), new Need("#stick", 2));
			example.recipes.put("#ingot", new Recipe(1, List.of(new Need("#raw", 1), new Need("#coal", 1)), null));
		}
		return example;
	}

	public static ItemStack exampleItem(String key) {
		return switch (key) {
			case "#ingot" -> new ItemStack(Items.IRON_INGOT);
			case "#stick" -> named(model(Items.END_ROD, "iron_rod"), "Iron Rod");
			case "#raw" -> new ItemStack(Items.RAW_IRON);
			default -> new ItemStack(Items.COAL);
		};
	}

	public static long exampleHave(String key) {
		return switch (key) {
			case "#ingot" -> 2;
			case "#stick" -> 2;
			case "#raw" -> 1;
			default -> 8;
		};
	}
}
