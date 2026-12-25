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

/** Apre le ricette in JEI. Da usare solo se JEI Ã¨ installato. */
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

	/** @return false se JEI non Ã¨ pronto o l'oggetto non c'Ã¨ */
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
