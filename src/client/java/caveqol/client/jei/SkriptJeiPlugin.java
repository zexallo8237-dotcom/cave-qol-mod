package caveqol.client.jei;

import caveqol.client.CaveQol;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.common.cache.CacheBuilder;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Plugin JEI: la categoria "Server Crafting" e gli oggetti personalizzati.
 *
 * Le ricette arrivano dal server dopo l'ingresso (RecipeSync), quindi si
 * aggiungono a runtime; se JEI riparte (o i dati arrivano prima di JEI)
 * vengono aggiunte di nuovo in onRuntimeAvailable.
 */
public class SkriptJeiPlugin implements IModPlugin {
	private static final Identifier UID = Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "recipes");

	/** Item che hanno già un subtype interpreter nel plugin vanilla di JEI: non vanno registrati di nuovo. */
	private static final Set<Item> VANILLA_SUBTYPES = Set.of(
		Items.TIPPED_ARROW, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION,
		Items.ENCHANTED_BOOK, Items.LIGHT, Items.PAINTING, Items.GOAT_HORN,
		Items.FIREWORK_ROCKET, Items.FIREWORK_STAR, Items.SUSPICIOUS_STEW,
		Items.OMINOUS_BOTTLE, Items.SHIELD, Items.DECORATED_POT
	);

	private static IJeiRuntime runtime;
	private static List<ItemStack> items = List.of();
	private static List<SkriptRecipe> recipes = List.of();
	private static List<MiningDrop> drops = List.of();
	private static List<LibraryUpgrade> library = List.of();
	private static List<MobDrop> mobs = List.of();
	private static List<LibraryNode> nodes = List.of();
	private static List<LibraryNode> addedNodes = List.of();
	private static List<FishLake> lakes = List.of();
	private static List<FishLake> addedLakes = List.of();
	private static Map<String, List<InfoRecipe>> info = Map.of();
	private static final Map<String, InfoCategory> INFO_CATEGORIES = new HashMap<>();
	private static Map<String, List<InfoRecipe>> addedInfo = Map.of();
	/** Ciò che è già stato aggiunto a JEI, da togliere al prossimo aggiornamento. */
	private static List<ItemStack> addedItems = List.of();
	private static List<SkriptRecipe> addedRecipes = List.of();
	private static List<MiningDrop> addedDrops = List.of();
	private static List<LibraryUpgrade> addedLibrary = List.of();
	private static List<MobDrop> addedMobs = List.of();
	/** Ingredienti vanilla (oggetti, liquidi, ...) tolti dalla lista di JEI, da rimettere quando si esce. */
	private static final List<Removed<?>> removedVanilla = new ArrayList<>();

	private record Removed<T>(IIngredientType<T> type, List<T> ingredients) {
		void restore(IIngredientManager manager) {
			manager.addIngredientsAtRuntime(type, ingredients);
		}
	}

	@Override
	public Identifier getPluginUid() {
		return UID;
	}

	/**
	 * Sottotipo degli item senza "item_id". Deve essere diverso da "nessun sottotipo":
	 * quando JEI toglie un ingrediente nasconde anche tutto ciò che ha lo stesso
	 * item di base se l'uid tolto coincide con l'item di base. Con questo la
	 * Cobblestone vanilla è [minecraft:cobblestone, vanilla] e toglierla non
	 * nasconde la Cobblestone del server [minecraft:cobblestone, cobblestone].
	 */
	private static final String VANILLA_SUBTYPE = "vanilla";

	/**
	 * Gli oggetti personalizzati sono item vanilla con "item_id" nel custom data:
	 * quel tag li distingue (Cobblestone Rod ≠ stick normale).
	 */
	@Override
	public void registerItemSubtypes(ISubtypeRegistration registration) {
		if (!JeiRecipes.active()) {
			return;
		}
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR || VANILLA_SUBTYPES.contains(item)) {
				continue;
			}
			registration.registerSubtypeInterpreter(item, (stack, context) -> {
				long start = System.nanoTime();
				String id = customItemId(stack);
				JeiTiming.subtype(System.nanoTime() - start);
				return id != null ? id : VANILLA_SUBTYPE;
			});
		}
	}

	/**
	 * item_id per custom data. CustomData è immutabile: si legge una volta sola
	 * (copyTag copia tutto l'NBT, e JEI chiama l'interpreter molto spesso).
	 * Chiavi deboli e confronto per identità: si svuota da sola.
	 */
	private static final Map<CustomData, Optional<String>> ITEM_ID_CACHE =
		CacheBuilder.newBuilder().weakKeys().<CustomData, Optional<String>>build().asMap();

	public static String customItemId(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return null;
		}
		return ITEM_ID_CACHE.computeIfAbsent(data, d -> d.copyTag().getString("item_id")).orElse(null);
	}

	@Override
	public void registerCategories(IRecipeCategoryRegistration registration) {
		if (!JeiRecipes.active()) {
			return;
		}
		var guiHelper = registration.getJeiHelpers().getGuiHelper();
		registration.addRecipeCategories(new SkriptCraftingCategory(guiHelper), new MiningDropCategory(guiHelper),
			new MobDropCategory(guiHelper), new LibraryNodeCategory(guiHelper), new LibraryUpgradeCategory(guiHelper),
			new FishLakeCategory(guiHelper));
		for (InfoCategory.Def def : InfoCategory.DEFS) {
			InfoCategory category = new InfoCategory(guiHelper, def);
			INFO_CATEGORIES.put(def.id(), category);
			registration.addRecipeCategories(category);
		}
	}

	@Override
	public void registerAdvanced(IAdvancedRegistration registration) {
		if (!JeiRecipes.active()) {
			return;
		}
		registration.addRecipeButtonFactory(new PinButton.Factory(registration.getJeiHelpers().getGuiHelper()));
	}

	// Niente crafting station: JEI nasconde una categoria se ha delle stazioni ma
	// nessuna è visibile, e il crafting table vanilla viene tolto dalla lista.

	@Override
	public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
		if (!JeiRecipes.active()) {
			return;
		}
		Theme.reset();
		runtime = jeiRuntime;
		// JEI appena (ri)partito: non contiene nulla di nostro
		resetState();
		apply();
	}

	@Override
	public void onRuntimeUnavailable() {
		runtime = null;
		resetState();
	}

	private static void resetState() {
		addedItems = List.of();
		addedRecipes = List.of();
		addedDrops = List.of();
		addedLibrary = List.of();
		addedMobs = List.of();
		addedInfo = Map.of();
		addedNodes = List.of();
		addedLakes = List.of();
		removedVanilla.clear();
	}

	/** Dati nuovi dal server. */
	public static void setData(List<ItemStack> newItems, List<SkriptRecipe> newRecipes, List<MiningDrop> newDrops,
			List<LibraryUpgrade> newLibrary, List<MobDrop> newMobs, Map<String, List<InfoRecipe>> newInfo,
			List<LibraryNode> newNodes, List<FishLake> newLakes) {
		items = newItems;
		recipes = newRecipes;
		drops = newDrops;
		library = newLibrary;
		mobs = newMobs;
		info = newInfo;
		nodes = newNodes;
		lakes = newLakes;
		apply();
	}

	/**
	 * Apre in JEI una scheda delle categorie generiche ("&lt;categoria&gt; &lt;id&gt;", dal
	 * lucchetto di una ricetta). @return false se non c'è.
	 */
	public static boolean openInfo(String link) {
		String[] parts = link.split(" ", 2);
		if (runtime == null || parts.length < 2) {
			return false;
		}
		InfoCategory category = INFO_CATEGORIES.get(parts[0]);
		if (category == null) {
			return false;
		}
		for (InfoRecipe r : info.getOrDefault(parts[0], List.of())) {
			if (r.id().equals(parts[1])) {
				runtime.getRecipesGui().showRecipes(category, List.of(r), List.of());
				return true;
			}
		}
		return false;
	}

	/** Uscita dal server: toglie tutto. */
	public static void clear() {
		setData(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of(), List.of(), List.of());
	}

	/**
	 * Ordine: via le nostre cose vecchie, poi (sul server) via gli ingredienti
	 * vanilla, e solo dopo si aggiungono oggetti e ricette del server: se si
	 * togliessero i vanilla dopo, JEI toglierebbe anche gli oggetti custom fatti
	 * sugli stessi item, e con loro le ricette.
	 */
	private static void apply() {
		if (runtime == null) {
			return;
		}
		IRecipeManager recipeManager = runtime.getRecipeManager();
		IIngredientManager ingredientManager = runtime.getIngredientManager();
		boolean serverActive = !items.isEmpty();

		if (!addedRecipes.isEmpty()) {
			recipeManager.hideRecipes(SkriptCraftingCategory.TYPE, addedRecipes);
		}
		if (!addedDrops.isEmpty()) {
			recipeManager.hideRecipes(MiningDropCategory.TYPE, addedDrops);
		}
		if (!addedLibrary.isEmpty()) {
			recipeManager.hideRecipes(LibraryUpgradeCategory.TYPE, addedLibrary);
		}
		if (!addedNodes.isEmpty()) {
			recipeManager.hideRecipes(LibraryNodeCategory.TYPE, addedNodes);
		}
		if (!addedLakes.isEmpty()) {
			recipeManager.hideRecipes(FishLakeCategory.TYPE, addedLakes);
		}
		if (!addedMobs.isEmpty()) {
			recipeManager.hideRecipes(MobDropCategory.TYPE, addedMobs);
		}
		for (Map.Entry<String, List<InfoRecipe>> e : addedInfo.entrySet()) {
			IRecipeType<InfoRecipe> type = InfoCategory.TYPES.get(e.getKey());
			if (type != null && !e.getValue().isEmpty()) {
				recipeManager.hideRecipes(type, e.getValue());
			}
		}
		if (!addedItems.isEmpty()) {
			ingredientManager.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, addedItems);
		}

		if (serverActive) {
			hideVanillaIngredients(ingredientManager);
		} else {
			restoreVanillaIngredients(ingredientManager);
		}

		if (!items.isEmpty()) {
			ingredientManager.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, items);
		}
		if (!recipes.isEmpty()) {
			recipeManager.addRecipes(SkriptCraftingCategory.TYPE, recipes);
		}
		if (!drops.isEmpty()) {
			recipeManager.addRecipes(MiningDropCategory.TYPE, drops);
		}
		if (!mobs.isEmpty()) {
			recipeManager.addRecipes(MobDropCategory.TYPE, mobs);
		}
		if (!library.isEmpty()) {
			recipeManager.addRecipes(LibraryUpgradeCategory.TYPE, library);
		}
		for (Map.Entry<String, List<InfoRecipe>> e : info.entrySet()) {
			IRecipeType<InfoRecipe> type = InfoCategory.TYPES.get(e.getKey());
			if (type != null && !e.getValue().isEmpty()) {
				recipeManager.addRecipes(type, e.getValue());
			}
		}
		if (!nodes.isEmpty()) {
			recipeManager.addRecipes(LibraryNodeCategory.TYPE, nodes);
		}
		if (!lakes.isEmpty()) {
			recipeManager.addRecipes(FishLakeCategory.TYPE, lakes);
		}
		addedLakes = lakes;
		addedNodes = nodes;
		addedInfo = info;
		addedItems = items;
		addedRecipes = recipes;
		addedDrops = drops;
		addedLibrary = library;
		addedMobs = mobs;

		setOtherCategoriesHidden(recipeManager, serverActive);
		if (serverActive) {
			reorderCustomItems();
		}
		logCustomItems(ingredientManager);
	}

	/**
	 * Ordine della lista = ordine mandato dal server (customItemOrder in items.sk).
	 * JEI ordina per "creative menu", cioè per l'indice con cui ha creato ogni
	 * elemento, e un oggetto tolto e rimesso tiene l'indice di prima: dopo un
	 * /skriptjei push gli oggetti nuovi finirebbero in fondo. Qui si riscrive
	 * l'indice dei nostri oggetti (API interna di JEI, via reflection: se cambia,
	 * si scrive nel log e la lista resta com'è).
	 */
	private static void reorderCustomItems() {
		try {
			Object api = runtime.getIngredientFilter();
			Field filterField = api.getClass().getDeclaredField("ingredientFilter");
			filterField.setAccessible(true);
			Object filter = filterField.get(api);
			Map<String, Integer> position = new HashMap<>();
			for (int i = 0; i < items.size(); i++) {
				String id = customItemId(items.get(i));
				if (id != null) {
					position.putIfAbsent(id, i);
				}
			}
			Collection<?> infos = (Collection<?>) filter.getClass().getMethod("getAllElementInfos").invoke(filter);
			int base = 0;
			List<Object[]> ours = new ArrayList<>();
			for (Object info : infos) {
				Object element = info.getClass().getMethod("getElement").invoke(info);
				Object typed = element.getClass().getMethod("getTypedIngredient").invoke(element);
				Object ingredient = typed.getClass().getMethod("getIngredient").invoke(typed);
				String id = ingredient instanceof ItemStack stack ? customItemId(stack) : null;
				Integer pos = id != null ? position.get(id) : null;
				if (pos == null) {
					int created = (int) element.getClass().getMethod("getCreatedIndex").invoke(element);
					base = Math.max(base, created + 1);
				} else {
					ours.add(new Object[] {element, pos});
				}
			}
			int changed = 0;
			for (Object[] entry : ours) {
				Field created = findField(entry[0].getClass(), "createdIndex");
				created.setAccessible(true);
				int wanted = base + (int) entry[1];
				if (created.getInt(entry[0]) != wanted) {
					created.setInt(entry[0], wanted);
					changed++;
				}
			}
			if (changed > 0) {
				filter.getClass().getMethod("onIngredientSortOrderConfigChanged").invoke(filter);
			}
			CaveQol.LOGGER.info("Ordine JEI: {} oggetti riordinati su {}", changed, ours.size());
		} catch (ReflectiveOperationException | RuntimeException e) {
			CaveQol.LOGGER.warn("Ordine JEI: riordino non riuscito ({})", e.toString());
		}
	}

	/** Posto di un oggetto nella lista di JEI (l'ordine mandato dal server), in fondo se non c'è. */
	public static int order(String key) {
		if (orderOf != items) {
			orderOf = items;
			ORDER.clear();
			for (int i = 0; i < items.size(); i++) {
				String id = customItemId(items.get(i));
				if (id != null) {
					ORDER.putIfAbsent(id, i);
				}
			}
		}
		return ORDER.getOrDefault(key, Integer.MAX_VALUE);
	}

	private static List<ItemStack> orderOf;
	private static final Map<String, Integer> ORDER = new HashMap<>();

	private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
		for (Class<?> c = type; c != null; c = c.getSuperclass()) {
			try {
				return c.getDeclaredField(name);
			} catch (NoSuchFieldException ignored) {
				// classe sopra
			}
		}
		throw new NoSuchFieldException(name);
	}

	/** Toglie dalla lista di JEI tutti gli ingredienti di ogni tipo tranne gli oggetti personalizzati. */
	private static void hideVanillaIngredients(IIngredientManager manager) {
		if (!removedVanilla.isEmpty()) {
			return;
		}
		int total = 0;
		for (IIngredientType<?> type : manager.getRegisteredIngredientTypes()) {
			total += hideType(manager, type);
		}
		CaveQol.LOGGER.info("Nascosti {} ingredienti vanilla dalla lista di JEI", total);
	}

	private static <T> int hideType(IIngredientManager manager, IIngredientType<T> type) {
		List<T> vanilla = manager.getAllIngredients(type).stream()
			.filter(ingredient -> !(ingredient instanceof ItemStack stack && customItemId(stack) != null))
			.toList();
		if (!vanilla.isEmpty()) {
			manager.removeIngredientsAtRuntime(type, vanilla);
			removedVanilla.add(new Removed<>(type, vanilla));
		}
		return vanilla.size();
	}

	private static void restoreVanillaIngredients(IIngredientManager manager) {
		for (Removed<?> removed : removedVanilla) {
			removed.restore(manager);
		}
		removedVanilla.clear();
	}

	/** Diagnostica: identificativo JEI degli oggetti custom e quanti sono davvero nella lista. */
	private static void logCustomItems(IIngredientManager manager) {
		if (items.isEmpty()) {
			return;
		}
		ItemStack first = items.getFirst();
		Object uid = manager.getIngredientHelper(VanillaTypes.ITEM_STACK).getUid(first, UidContext.Ingredient);
		Collection<ItemStack> all = manager.getAllIngredients(VanillaTypes.ITEM_STACK);
		long custom = all.stream().filter(stack -> customItemId(stack) != null).count();
		CaveQol.LOGGER.info("Uid JEI di {}: {}; oggetti nella lista: {} (custom: {})",
			customItemId(first), uid, all.size(), custom);
	}

	/**
	 * Sul server con le ricette Skript si vedono solo quelle: tutte le altre
	 * categorie (crafting vanilla, fornace, ...) vengono nascoste, e tornano
	 * visibili quando si esce (sugli altri server JEI resta normale).
	 */
	private static void setOtherCategoriesHidden(IRecipeManager recipeManager, boolean hidden) {
		List<IRecipeType<?>> types = runtime.getJeiHelpers().getAllRecipeTypes()
			.filter(type -> !type.equals(SkriptCraftingCategory.TYPE) && !type.equals(MiningDropCategory.TYPE)
				&& !type.equals(LibraryUpgradeCategory.TYPE) && !type.equals(MobDropCategory.TYPE)
				&& !type.equals(LibraryNodeCategory.TYPE) && !type.equals(FishLakeCategory.TYPE) && !InfoCategory.TYPES.containsValue(type))
			.toList();
		for (IRecipeType<?> type : types) {
			if (hidden) {
				recipeManager.hideRecipeCategory(type);
			} else {
				recipeManager.unhideRecipeCategory(type);
			}
		}
		CaveQol.LOGGER.info("{} {} categorie di JEI", hidden ? "Nascoste" : "Rese visibili", types.size());
	}
}
