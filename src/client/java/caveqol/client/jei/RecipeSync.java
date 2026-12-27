package caveqol.client.jei;

import caveqol.client.CaveQol;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Riceve dal server le ricette di crafting.sk.
 *
 * Il mod manda "/skriptjei sync" (solo se il server ha quel comando); lo script
 * jei.sk risponde con messaggi di sistema che iniziano con {@link #MARKER}:
 * <pre>
 *   begin
 *   item &lt;chiave&gt; &lt;SNBT completo dell'oggetto&gt;
 *   recipe &lt;id&gt; &lt;chiave risultato&gt; &lt;quantità&gt; &lt;9 caselle "chiave*quantità" o "-"&gt; [requisito]
 *   node &lt;drop&gt; &lt;Breaking Power&gt; &lt;durezza&gt; &lt;exp Mining&gt; &lt;nome nel Mining Index&gt;
 *   nodeblock &lt;drop&gt; &lt;id del blocco&gt;
 *   raredrop &lt;drop&gt; &lt;oggetto&gt; &lt;1 su N&gt; &lt;rarità&gt;
 *   mob &lt;drop&gt; &lt;danno in cuori&gt; &lt;% di spawn&gt; &lt;nome&gt;
 *   mobicon &lt;drop&gt; &lt;SNBT dell'icona&gt;
 *   mobrarity &lt;drop&gt; &lt;rarità&gt; &lt;%&gt; &lt;vita in cuori&gt; &lt;exp&gt; &lt;loot min&gt; &lt;loot max&gt;
 *   mobdrop &lt;drop&gt; &lt;oggetto&gt; &lt;rarità&gt; &lt;% per ogni rarità del mob, separate da virgole&gt;
 *   libupgrade &lt;id&gt; &lt;tomo&gt; &lt;quantità&gt; &lt;livello&gt;/&lt;livelli&gt; &lt;SNBT dell'icona&gt;
 *   fishlake &lt;chiave&gt; &lt;Fishing Power&gt; &lt;colore&gt; &lt;pesce:%:exp,...&gt; &lt;nome&gt;
 *   end
 * </pre>
 * Questi messaggi non compaiono in chat.
 */
public final class RecipeSync {
	public static final String MARKER = "§§skriptjei ";
	private static final String COMMAND = "skriptjei";
	/** Per quanti tick dopo l'ingresso si aspetta che il server mandi l'elenco dei comandi. */
	private static final int REQUEST_TIMEOUT_TICKS = 200;

	/** Oggetti personalizzati ricevuti, per chiave (item_id). */
	private static final Map<String, ItemStack> ITEMS = new LinkedHashMap<>();
	/** Oggetti usati solo come icona (riga "icon"): non entrano nella lista di JEI. */
	private static final Map<String, ItemStack> ICONS = new LinkedHashMap<>();
	/** Righe "info" delle categorie generiche. */
	private static final List<String> INFO_LINES = new ArrayList<>();
	private static final List<String> LIBNODE_LINES = new ArrayList<>();
	private static final List<String> LAKE_LINES = new ArrayList<>();
	/** Ricetta → scheda che la sblocca (riga "recipelink"). */
	private static final Map<String, String> REQ_LINKS = new LinkedHashMap<>();
	private static final List<String> RECIPE_LINES = new ArrayList<>();
	/** Tipi di nodo per drop: "&lt;tier&gt; &lt;durezza&gt; &lt;exp&gt; &lt;nome&gt;". */
	private static final Map<String, String> NODE_LINES = new LinkedHashMap<>();
	private static final Map<String, List<ItemStack>> NODE_BLOCKS = new LinkedHashMap<>();
	/** Exp vanilla per tipo di nodo (riga "nodexp"). */
	private static final Map<String, String> NODE_XP = new LinkedHashMap<>();
	private static final Map<String, List<String>> RARE_LINES = new LinkedHashMap<>();
	private static final List<String> LIBRARY_LINES = new ArrayList<>();
	/** Mob dei minerali per drop: "&lt;danno&gt; &lt;% di spawn&gt; &lt;nome&gt;". */
	private static final Map<String, String> MOB_LINES = new LinkedHashMap<>();
	private static final Map<String, ItemStack> MOB_ICONS = new LinkedHashMap<>();
	private static final Map<String, List<String>> MOB_RARITIES = new LinkedHashMap<>();
	private static final Map<String, List<String>> MOB_DROPS = new LinkedHashMap<>();

	/** Id della ricetta fissata, "-" se nessuna. */
	private static String pinned = "-";
	private static boolean receiving;
	private static boolean requested;
	private static int ticksInWorld;

	private RecipeSync() {
	}

	public static void onJoin() {
		reset();
	}

	public static void onDisconnect() {
		reset();
		SkriptJeiPlugin.clear();
	}

	private static void reset() {
		requested = false;
		ticksInWorld = 0;
		receiving = false;
		pinned = "-";
		clearData();
	}

	public static boolean isPinned(String recipe) {
		return pinned.equals(recipe);
	}

	/** Il server ha /cavepin: senza, niente puntina accanto alle ricette. */
	public static boolean canPin() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && connection.getCommands().getRoot().getChild("cavepin") != null;
	}

	/** Fissa la ricetta, o la toglie se è già fissata; lo stato nuovo lo manda il server. */
	public static void togglePin(String recipe) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection != null) {
			connection.sendCommand("cavepin recipe " + recipe);
		}
	}

	private static void clearData() {
		ITEMS.clear();
		RECIPE_LINES.clear();
		NODE_LINES.clear();
		NODE_BLOCKS.clear();
		NODE_XP.clear();
		ICONS.clear();
		INFO_LINES.clear();
		LIBNODE_LINES.clear();
		LAKE_LINES.clear();
		REQ_LINKS.clear();
		RARE_LINES.clear();
		LIBRARY_LINES.clear();
		MOB_LINES.clear();
		MOB_ICONS.clear();
		MOB_RARITIES.clear();
		MOB_DROPS.clear();
	}

	/** Ogni tick: appena il server ha mandato i comandi e conosce /skriptjei, chiede le ricette. */
	public static void tick(Minecraft mc) {
		JeiTiming.tick();
		ClientPacketListener connection = mc.getConnection();
		if (requested || mc.player == null || connection == null) {
			return;
		}
		ticksInWorld++;
		if (ticksInWorld > REQUEST_TIMEOUT_TICKS) {
			// il server non ha lo script: niente richiesta, così non appare "Unknown command"
			requested = true;
			return;
		}
		if (connection.getCommands().getRoot().getChild(COMMAND) != null) {
			requested = true;
			connection.sendCommand(COMMAND + " sync");
			CaveQol.LOGGER.info("Richieste le ricette al server");
		}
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
			handleLine(text.substring(MARKER.length()));
		} catch (Exception e) {
			CaveQol.LOGGER.error("Riga non valida dal server: {}", text, e);
		}
		return false;
	}

	private static void handleLine(String line) throws Exception {
		String[] head = line.split(" ", 2);
		switch (head[0]) {
			// ricetta fissata (qol.sk): arriva anche fuori da begin/end
			case "pin" -> pinned = head[1].trim();
			case "begin" -> {
				receiving = true;
				clearData();
			}
			case "item" -> {
				if (!receiving) {
					return;
				}
				String[] parts = head[1].split(" ", 2);
				ITEMS.put(parts[0], parseItem(parts[1]));
			}
			case "recipe" -> {
				if (receiving) {
					RECIPE_LINES.add(head[1]);
				}
			}
			case "node" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					NODE_LINES.put(parts[0], parts[1]);
				}
			}
			case "nodexp" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					NODE_XP.put(parts[0], parts[1].trim());
				}
			}
			case "nodeblock" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(parts[1].trim()));
					if (item != Items.AIR) {
						NODE_BLOCKS.computeIfAbsent(parts[0], k -> new ArrayList<>()).add(new ItemStack(item));
					}
				}
			}
			case "raredrop" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					RARE_LINES.computeIfAbsent(parts[0], k -> new ArrayList<>()).add(parts[1]);
				}
			}
			case "mob" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					MOB_LINES.put(parts[0], parts[1]);
				}
			}
			case "mobicon" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					MOB_ICONS.put(parts[0], parseItem(parts[1]));
				}
			}
			case "mobrarity" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					MOB_RARITIES.computeIfAbsent(parts[0], k -> new ArrayList<>()).add(parts[1]);
				}
			}
			case "mobdrop" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					MOB_DROPS.computeIfAbsent(parts[0], k -> new ArrayList<>()).add(parts[1]);
				}
			}
			case "icon" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					ICONS.put(parts[0], parseItem(parts[1]));
				}
			}
			case "recipelink" -> {
				if (receiving) {
					String[] parts = head[1].split(" ", 2);
					REQ_LINKS.put(parts[0], parts[1].trim());
				}
			}
			case "libnode" -> {
				if (receiving) {
					LIBNODE_LINES.add(head[1]);
				}
			}
			case "fishlake" -> {
				if (receiving) {
					LAKE_LINES.add(head[1]);
				}
			}
			case "info" -> {
				if (receiving) {
					INFO_LINES.add(head[1]);
				}
			}
			case "libupgrade" -> {
				if (receiving) {
					LIBRARY_LINES.add(head[1]);
				}
			}
			case "end" -> {
				if (!receiving) {
					return;
				}
				receiving = false;
				List<SkriptRecipe> recipes = new ArrayList<>();
				for (String r : RECIPE_LINES) {
					SkriptRecipe recipe = parseRecipe(r);
					if (recipe != null) {
						recipes.add(recipe);
					}
				}
				List<MiningDrop> drops = new ArrayList<>();
				for (Map.Entry<String, String> node : NODE_LINES.entrySet()) {
					MiningDrop drop = parseNode(node.getKey(), node.getValue());
					if (drop != null) {
						drops.add(drop);
					}
				}
				List<LibraryUpgrade> library = new ArrayList<>();
				for (String l : LIBRARY_LINES) {
					LibraryUpgrade upgrade = parseLibrary(l);
					if (upgrade != null) {
						library.add(upgrade);
					}
				}
				List<MobDrop> mobs = new ArrayList<>();
				for (Map.Entry<String, String> m : MOB_LINES.entrySet()) {
					MobDrop mob = parseMob(m.getKey(), m.getValue());
					if (mob != null) {
						mobs.add(mob);
					}
				}
				CaveQol.LOGGER.info("Ricevuti {} oggetti, {} ricette, {} tipi di nodo, {} mob e {} upgrade della libreria dal server",
					ITEMS.size(), recipes.size(), drops.size(), mobs.size(), library.size());
				Map<String, List<InfoRecipe>> info = new LinkedHashMap<>();
				for (String l : INFO_LINES) {
					InfoRecipe r = parseInfo(l);
					if (r != null) {
						info.computeIfAbsent(r.category(), k -> new ArrayList<>()).add(r);
					}
				}
				List<LibraryNode> nodes = new ArrayList<>();
				for (String l : LIBNODE_LINES) {
					LibraryNode n = parseLibNode(l);
					if (n != null) {
						nodes.add(n);
					}
				}
				SkriptJeiPlugin.setData(List.copyOf(ITEMS.values()), recipes, drops, library, mobs, info, nodes,
					LAKE_LINES.stream().map(RecipeSync::parseLake).toList());
			}
			default -> CaveQol.LOGGER.warn("Riga sconosciuta dal server: {}", line);
		}
	}

	private static ItemStack parseItem(String snbt) throws Exception {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null) {
			throw new IllegalStateException("Non connesso");
		}
		CompoundTag tag = TagParser.parseCompoundFully(snbt);
		return ItemStack.CODEC
			.parse(connection.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag)
			.getOrThrow();
	}

	/** "&lt;id&gt; &lt;risultato&gt; &lt;quantità&gt; &lt;caselle&gt; [requisito]" */
	private static SkriptRecipe parseRecipe(String line) {
		String[] parts = line.split(" ", 5);
		if (parts.length < 4) {
			CaveQol.LOGGER.warn("Ricetta incompleta: {}", line);
			return null;
		}
		ItemStack result = ITEMS.get(parts[1]);
		if (result == null) {
			CaveQol.LOGGER.warn("Ricetta {}: oggetto sconosciuto {}", parts[0], parts[1]);
			return null;
		}
		result = result.copyWithCount(Integer.parseInt(parts[2]));

		String[] cellDefs = parts[3].split(",");
		List<ItemStack> cells = new ArrayList<>(9);
		for (int i = 0; i < 9; i++) {
			String def = i < cellDefs.length ? cellDefs[i] : "-";
			if (def.equals("-")) {
				cells.add(ItemStack.EMPTY);
				continue;
			}
			String[] keyAmount = def.split("\\*");
			ItemStack item = ITEMS.get(keyAmount[0]);
			if (item == null) {
				CaveQol.LOGGER.warn("Ricetta {}: ingrediente sconosciuto {}", parts[0], keyAmount[0]);
				return null;
			}
			int amount = keyAmount.length > 1 ? Integer.parseInt(keyAmount[1]) : 1;
			cells.add(item.copyWithCount(amount));
		}

		String requirement = parts.length > 4 ? stripColors(parts[4]).trim() : "";
		return new SkriptRecipe(parts[0], List.copyOf(cells), result, requirement,
			REQ_LINKS.getOrDefault(parts[0], ""));
	}

	/**
	 * "&lt;categoria&gt; &lt;id&gt; &lt;entrate&gt; || &lt;uscite&gt; || &lt;righe&gt;": caselle e righe separate da " ;; ",
	 * casella = "chiave*n,chiave*n ## tooltip ## ...".
	 */
	private static InfoRecipe parseInfo(String line) {
		String[] head = line.split(" ", 3);
		if (head.length < 3) {
			return null;
		}
		String[] parts = head[2].split(" \\|\\| ", -1);
		List<InfoRecipe.Slot> inputs = parseSlots(parts[0], line);
		List<InfoRecipe.Slot> outputs = parts.length > 1 ? parseSlots(parts[1], line) : List.of();
		if (inputs == null || outputs == null) {
			return null;
		}
		List<String> lines = new ArrayList<>();
		if (parts.length > 2) {
			for (String l : parts[2].split(" ;; ")) {
				if (!l.isBlank()) {
					lines.add(l.trim());
				}
			}
		}
		return new InfoRecipe(head[0], head[1], inputs, outputs, lines);
	}

	private static FishLake parseLake(String line) {
		String[] p = line.split(" ", 5);
		List<FishLake.Catch> list = new ArrayList<>();
		for (String c : p[3].split(",")) {
			String[] v = c.split(":");
			if (ITEMS.containsKey(v[0])) {
				list.add(new FishLake.Catch(ITEMS.get(v[0]), v[1], v[2]));
			}
		}
		return new FishLake(p[0], p[4], Integer.parseInt(p[2], 16), Integer.parseInt(p[1]), List.copyOf(list));
	}

	/** "&lt;id&gt; &lt;tipo&gt; &lt;tomo*n,...&gt; &lt;albero&gt; || &lt;SNBT dell'icona&gt;" */
	private static LibraryNode parseLibNode(String line) {
		try {
			String[] halves = line.split(" \\|\\| ", 2);
			String[] parts = halves[0].split(" ", 4);
			List<ItemStack> tomes = new ArrayList<>();
			for (String t : parts[2].split(",")) {
				String[] keyAmount = t.split("\\*");
				ItemStack tome = ITEMS.get(keyAmount[0]);
				if (tome == null) {
					CaveQol.LOGGER.warn("Libreria {}: tomo sconosciuto {}", parts[0], keyAmount[0]);
					return null;
				}
				tomes.add(tome.copyWithCount(keyAmount.length > 1 ? Integer.parseInt(keyAmount[1]) : 1));
			}
			return new LibraryNode(parts[0], parts[1].equals("modifier"), List.copyOf(tomes),
				parts.length > 3 ? parts[3] : "", parseItem(halves[1]));
		} catch (Exception e) {
			CaveQol.LOGGER.warn("Upgrade della libreria non valido: {}", line, e);
			return null;
		}
	}

	private static List<InfoRecipe.Slot> parseSlots(String text, String line) {
		List<InfoRecipe.Slot> slots = new ArrayList<>();
		for (String def : text.split(" ;; ")) {
			if (def.isBlank()) {
				continue;
			}
			String[] tipParts = def.split(" ## ");
			List<ItemStack> stacks = new ArrayList<>();
			for (String alt : tipParts[0].trim().split(",")) {
				String[] keyAmount = alt.split("\\*");
				ItemStack item = ITEMS.containsKey(keyAmount[0]) ? ITEMS.get(keyAmount[0]) : ICONS.get(keyAmount[0]);
				if (item == null) {
					CaveQol.LOGGER.warn("Info: oggetto sconosciuto {} in {}", keyAmount[0], line);
					continue;
				}
				int amount = keyAmount.length > 1 ? Integer.parseInt(keyAmount[1]) : 1;
				stacks.add(item.copyWithCount(amount));
			}
			if (stacks.isEmpty()) {
				return null;
			}
			List<String> tips = new ArrayList<>();
			for (int i = 1; i < tipParts.length; i++) {
				tips.add(tipParts[i].trim());
			}
			slots.add(new InfoRecipe.Slot(List.copyOf(stacks), List.copyOf(tips)));
		}
		return slots;
	}

	/** "&lt;id&gt; &lt;tomo&gt; &lt;quantità&gt; &lt;livello&gt;/&lt;livelli&gt; &lt;SNBT dell'icona&gt;" */
	private static LibraryUpgrade parseLibrary(String line) {
		String[] parts = line.split(" ", 5);
		if (parts.length < 5) {
			CaveQol.LOGGER.warn("Upgrade della libreria incompleto: {}", line);
			return null;
		}
		ItemStack tome = ITEMS.get(parts[1]);
		if (tome == null) {
			CaveQol.LOGGER.warn("Upgrade {}: tomo sconosciuto {}", parts[0], parts[1]);
			return null;
		}
		try {
			ItemStack icon = parseItem(parts[4]);
			return new LibraryUpgrade(parts[0], tome.copyWithCount(Integer.parseInt(parts[2])), icon, parts[3]);
		} catch (Exception e) {
			CaveQol.LOGGER.warn("Upgrade {}: icona non valida", parts[0], e);
			return null;
		}
	}

	/** "&lt;tier&gt; &lt;durezza&gt; &lt;exp&gt; &lt;nome&gt;" + blocchi e drop rari dello stesso drop. */
	private static MiningDrop parseNode(String dropKey, String line) {
		String[] parts = line.split(" ", 4);
		ItemStack main = ITEMS.get(dropKey);
		if (main == null || parts.length < 3) {
			CaveQol.LOGGER.warn("Nodo {} non valido: {}", dropKey, line);
			return null;
		}
		String name = parts.length > 3 ? stripColors(parts[3]).trim() : dropKey;
		List<MiningDrop.RareDrop> rare = new ArrayList<>();
		for (String r : RARE_LINES.getOrDefault(dropKey, List.of())) {
			String[] rp = r.split(" ");
			ItemStack item = ITEMS.get(rp[0]);
			if (item == null || rp.length < 2) {
				CaveQol.LOGGER.warn("Drop raro di {} non valido: {}", dropKey, r);
				continue;
			}
			rare.add(new MiningDrop.RareDrop(item, Double.parseDouble(rp[1]), rp.length > 2 ? rp[2] : "common"));
		}
		List<ItemStack> blocks = NODE_BLOCKS.getOrDefault(dropKey, List.of());
		if (blocks.isEmpty()) {
			blocks = List.of(main);
		}
		return new MiningDrop(dropKey, name, List.copyOf(blocks), main, List.copyOf(rare), parts[0], parts[1], parts[2],
			NODE_XP.getOrDefault(dropKey, "0"));
	}

	/** "&lt;danno&gt; &lt;% di spawn&gt; &lt;nome&gt;" + icona, rarità e drop rari dello stesso mob. */
	private static MobDrop parseMob(String dropKey, String line) {
		String[] parts = line.split(" ", 3);
		ItemStack main = ITEMS.get(dropKey);
		ItemStack icon = MOB_ICONS.get(dropKey);
		List<MobDrop.Rarity> rarities = new ArrayList<>();
		for (String r : MOB_RARITIES.getOrDefault(dropKey, List.of())) {
			String[] rp = r.split(" ");
			if (rp.length < 6) {
				CaveQol.LOGGER.warn("Rarità del mob {} non valida: {}", dropKey, r);
				continue;
			}
			rarities.add(new MobDrop.Rarity(rp[0], rp[1], rp[2], rp[3], rp[4], rp[5]));
		}
		if (main == null || icon == null || parts.length < 3 || rarities.isEmpty()) {
			CaveQol.LOGGER.warn("Mob {} non valido: {}", dropKey, line);
			return null;
		}
		List<MobDrop.RareDrop> rare = new ArrayList<>();
		for (String d : MOB_DROPS.getOrDefault(dropKey, List.of())) {
			String[] dp = d.split(" ");
			ItemStack item = ITEMS.get(dp[0]);
			if (item == null || dp.length < 3) {
				CaveQol.LOGGER.warn("Drop raro del mob {} non valido: {}", dropKey, d);
				continue;
			}
			rare.add(new MobDrop.RareDrop(item, dp[1], List.of(dp[2].split(","))));
		}
		List<ItemStack> blocks = NODE_BLOCKS.getOrDefault(dropKey, List.of());
		if (blocks.isEmpty()) {
			blocks = List.of(main);
		}
		return new MobDrop(dropKey, stripColors(parts[2]).trim(), icon, List.copyOf(blocks), main,
			parts[0], parts[1], List.copyOf(rarities), List.copyOf(rare));
	}

	/** Toglie i codici colore "&amp;c" / "§c" rimasti nel testo. */
	private static String stripColors(String text) {
		return text.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "");
	}
}
