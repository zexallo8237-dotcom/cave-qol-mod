package caveqol.client.jei;

import caveqol.client.CaveQol;

import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.buttons.IButtonState;
import mezz.jei.api.gui.buttons.IIconButtonController;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Puntina accanto alle nostre ricette: azzurra = fissa la ricetta, verde = già fissata (clic = togli). */
final class PinButton implements IIconButtonController {
	private static final int SIZE = 10;
	private final String recipe;
	private final IDrawable off;
	private final IDrawable on;

	private PinButton(String recipe, IDrawable off, IDrawable on) {
		this.recipe = recipe;
		this.off = off;
		this.on = on;
	}

	static final class Factory implements IRecipeButtonControllerFactory {
		private final IDrawable off;
		private final IDrawable on;

		Factory(IGuiHelper helper) {
			off = icon(helper, "pin");
			on = icon(helper, "pin_on");
		}

		private static IDrawable icon(IGuiHelper helper, String name) {
			Identifier id = Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/jei/" + name + ".png");
			return helper.drawableBuilder(id, 0, 0, SIZE, SIZE).setTextureSize(SIZE, SIZE).build();
		}

		@Override
		public <T> IIconButtonController createButtonController(IRecipeLayoutDrawable<T> layout) {
			if (layout.getRecipe() instanceof SkriptRecipe skript && RecipeSync.canPin()) {
				return new PinButton(skript.id(), off, on);
			}
			return null;
		}
	}

	@Override
	public boolean onPress(IJeiUserInput input) {
		if (!input.isSimulate()) {
			RecipeSync.togglePin(recipe);
		}
		return true;
	}

	@Override
	public void updateState(IButtonState state) {
		state.setIcon(RecipeSync.isPinned(recipe) ? on : off);
	}

	@Override
	public void initState(IButtonState state) {
		updateState(state);
	}

	@Override
	public void getTooltips(ITooltipBuilder tooltip) {
		tooltip.add(Component.literal(RecipeSync.isPinned(recipe) ? "§cUnpin Recipe" : "§bPin Recipe"));
	}
}
