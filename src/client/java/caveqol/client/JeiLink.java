package caveqol.client;

import java.util.List;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import caveqol.client.jei.SkriptCraftingCategory;
import caveqol.client.jei.SkriptRecipe;

/** Apre le ricette in JEI. Da usare solo se JEI è installato. */
public class JeiLink implements IModPlugin {
	private static final Identifier CRAFTING = Identifier.fromNamespaceAndPath("skriptjei", "crafting");
	private static IJeiRuntime runtime;

	@Override
	public Identifier getPluginUid() {
		return Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "plugin");
	}

	/** Lo sfondo dei pulsanti di JEI, anche con i resource pack che lo cambiano (ThemeButtons). */
	static void button(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int size, boolean enabled, boolean over) {
		var textures = mezz.jei.common.Internal.getTextures();
		(!enabled ? textures.getButtonDisabled() : over ? textures.getButtonHighlight() : textures.getButtonEnabled()).draw(g, x, y, size, size);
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

	/** Il + accanto alle ricette riempie la griglia di crafting dei PV: ci va solo quello che si ha. */
	@Override
	public void registerRecipeTransferHandlers(mezz.jei.api.registration.IRecipeTransferRegistration registration) {
		if (!caveqol.client.jei.JeiRecipes.active()) {
			return;
		}
		var helper = registration.getTransferHelper();
		registration.addRecipeTransferHandler(new mezz.jei.api.recipe.transfer.IRecipeTransferHandler<ChestMenu, SkriptRecipe>() {
			@Override
			public Class<? extends ChestMenu> getContainerClass() {
				return ChestMenu.class;
			}

			@Override
			public java.util.Optional<MenuType<ChestMenu>> getMenuType() {
				return java.util.Optional.of(MenuType.GENERIC_9x1);
			}

			@Override
			public mezz.jei.api.recipe.types.IRecipeType<SkriptRecipe> getRecipeType() {
				return SkriptCraftingCategory.TYPE;
			}

			@Override
			public mezz.jei.api.recipe.transfer.IRecipeTransferError transferRecipe(ChestMenu menu, SkriptRecipe recipe, mezz.jei.api.gui.ingredient.IRecipeSlotsView slots, net.minecraft.world.entity.player.Player player, boolean max, boolean go) {
				if (!VaultData.canCraft()) {
					return helper.createInternalError();
				}
				if (!recipe.requirement().isEmpty()) {
					return helper.createUserErrorWithTooltip(Component.literal(recipe.requirement()));
				}
				// come JEI: se un oggetto manca del tutto il + è spento e la casella è rossa
				var views = slots.getSlotViews(RecipeIngredientRole.INPUT);
				java.util.Map<String, Integer> left = new java.util.HashMap<>();
				List<mezz.jei.api.gui.ingredient.IRecipeSlotView> missing = new java.util.ArrayList<>();
				List<mezz.jei.api.gui.ingredient.IRecipeSlotView> few = new java.util.ArrayList<>();
				java.util.Map<String, int[]> short_ = new java.util.LinkedHashMap<>();
				java.util.Map<String, ItemStack> items = new java.util.HashMap<>();
				for (int i = 0; i < 9 && i < views.size(); i++) {
					ItemStack stack = recipe.cells().get(i);
					String key = stack.isEmpty() ? null : caveqol.client.jei.SkriptJeiPlugin.customItemId(stack);
					if (key == null) {
						continue;
					}
					int have = left.computeIfAbsent(key, VaultData::have);
					int[] sum = short_.computeIfAbsent(key, k -> new int[] {have, 0});
					sum[1] += stack.getCount();
					items.put(key, stack);
					left.put(key, Math.max(0, have - stack.getCount()));
					if (sum[0] == 0) {
						missing.add(views.get(i));
					} else if (have < stack.getCount()) {
						few.add(views.get(i));
					}
				}
				if (!missing.isEmpty()) {
					return helper.createUserErrorForMissingSlots(Component.translatable("jei.tooltip.error.recipe.transfer.missing"), missing);
				}
				if (go) {
					VaultData.fill(recipe.id(), max);
				}
				if (few.isEmpty()) {
					return null;
				}
				// ci sono tutti ma non abbastanza: arancione, si preme lo stesso e va quello che c'è
				short_.values().removeIf(n -> n[0] >= n[1]);
				return new mezz.jei.api.recipe.transfer.IRecipeTransferError() {
					@Override
					public Type getType() {
						return Type.COSMETIC;
					}

					@Override
					public void showError(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, mezz.jei.api.gui.ingredient.IRecipeSlotsView view, int x, int y) {
						g.pose().pushMatrix();
						g.pose().translate(x, y);
						few.forEach(slot -> slot.drawHighlight(g, 0x80FFA500));
						g.pose().popMatrix();
					}

					@Override
					public void getTooltip(mezz.jei.api.gui.builder.ITooltipBuilder tooltip) {
						tooltip.add(Component.translatable("jei.tooltip.transfer"));
						tooltip.add(PinData.legacy("&6Not enough items:"));
						short_.forEach((key, n) -> tooltip.add(PinData.legacy(" &6" + n[0] + "&7/" + n[1] + " ").copy().append(items.get(key).getHoverName())));
					}
				};
			}
		}, SkriptCraftingCategory.TYPE);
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
