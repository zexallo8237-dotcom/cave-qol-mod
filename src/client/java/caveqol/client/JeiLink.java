package caveqol.client;

import java.util.List;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Apre le ricette in JEI. Da usare solo se JEI è installato. */
public class JeiLink implements IModPlugin {
	private static final Identifier CRAFTING = Identifier.fromNamespaceAndPath("skriptjei", "crafting");
	private static IJeiRuntime runtime;

	@Override
	public Identifier getPluginUid() {
		return Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "plugin");
	}

	/** Gli oggetti di JEI lasciano libero il posto dei riquadri. */
	@Override
	public void registerGuiHandlers(mezz.jei.api.registration.IGuiHandlerRegistration registration) {
		registration.addGlobalGuiHandler(new mezz.jei.api.gui.handlers.IGlobalGuiHandler() {
			@Override
			public java.util.Collection<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas() {
				return Dock.areas();
			}
		});
		// Player Vault: i tasti di JEI valgono anche sugli oggetti della griglia
		registration.addGuiContainerHandler(VaultScreen.class, new mezz.jei.api.gui.handlers.IGuiContainerHandler<VaultScreen>() {
			@Override
			public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(VaultScreen screen) {
				return screen.extra();
			}

			@Override
			public java.util.Optional<? extends mezz.jei.api.runtime.IClickableIngredient<?>> getClickableIngredientUnderMouse(mezz.jei.api.gui.builder.IClickableIngredientFactory factory, VaultScreen screen, double x, double y) {
				ItemStack stack = screen.under(x, y);
				return stack == null || stack.isEmpty() ? java.util.Optional.empty()
						: factory.createBuilder(VanillaTypes.ITEM_STACK, stack).buildWithArea((int) x, (int) y, 1, 1);
			}
		});
	}

	@Override
	public void onRuntimeAvailable(IJeiRuntime jei) {
		runtime = jei;
	}

	@Override
	public void onRuntimeUnavailable() {
		runtime = null;
	}

	/** Si sta scrivendo nella barra di ricerca. */
	static boolean typing() {
		return runtime != null && runtime.getIngredientListOverlay().hasKeyboardFocus();
	}

	/** Testo nella barra di ricerca, vuoto se la lista di JEI è nascosta. */
	public static String filter() {
		return runtime == null || !runtime.getIngredientListOverlay().isListDisplayed() ? "" : runtime.getIngredientFilter().getFilterText();
	}

	/** @return false se JEI non è pronto o l'oggetto non c'è */
	public static boolean show(ItemStack stack) {
		if (runtime == null || stack.isEmpty()) {
			return false;
		}
		IFocus<ItemStack> focus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack);
		// prima il crafting del server: lo stesso oggetto c'è anche in altre schede (Collections...)
		var categories = runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get().toList();
		if (categories.isEmpty()) {
			return false;
		}
		for (IRecipeCategory<?> category : categories) {
			if (category.getRecipeType().getUid().equals(CRAFTING)) {
				showIn(category, focus);
				return true;
			}
		}
		runtime.getRecipesGui().show(focus);
		return true;
	}

	private static <T> void showIn(IRecipeCategory<T> category, IFocus<ItemStack> focus) {
		List<T> recipes = runtime.getRecipeManager().createRecipeLookup(category.getRecipeType()).limitFocus(List.of(focus)).get().toList();
		runtime.getRecipesGui().showRecipes(category, recipes, List.of(focus));
	}
}
