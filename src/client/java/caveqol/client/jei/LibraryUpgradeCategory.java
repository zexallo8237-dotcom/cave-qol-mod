package caveqol.client.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

/**
 * Upgrade della Enchant Library: tomo (con la quantità) → upgrade. Cercando gli
 * utilizzi di un tomo si vedono tutti gli upgrade che sblocca.
 */
public class LibraryUpgradeCategory implements IRecipeCategory<LibraryUpgrade> {
	public static final IRecipeType<LibraryUpgrade> TYPE =
		IRecipeType.create(JeiRecipes.NAMESPACE, "enchant_library", LibraryUpgrade.class);

	private static final int WIDTH = 186;
	private static final int TOP = 1;
	private static final int NODE_X = 48;
	private static final int TEXT_X = NODE_X + 22;
	private static final int HEIGHT = 20;

	private final IDrawable icon;

	public LibraryUpgradeCategory(IGuiHelper guiHelper) {
		this.icon = guiHelper.createDrawableItemLike(Items.CHISELED_BOOKSHELF);
	}

	@Override
	public IRecipeType<LibraryUpgrade> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		return Component.literal("Enchant Library");
	}

	@Override
	public int getWidth() {
		return WIDTH;
	}

	@Override
	public int getHeight() {
		return HEIGHT;
	}

	@Override
	public IDrawable getIcon() {
		return icon;
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, LibraryUpgrade recipe, IFocusGroup focuses) {
		builder.addInputSlot(1, TOP + 1)
			.setStandardSlotBackground()
			.add(recipe.tome())
			.addRichTooltipCallback((view, tooltip) -> {
				tooltip.add(Component.literal(" "));
				tooltip.add(Component.literal("Donate " + recipe.tome().getCount() + " to the Enchant Library")
					.withStyle(ChatFormatting.YELLOW));
			});
		builder.addOutputSlot(NODE_X + 1, TOP + 1).add(recipe.icon());
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, LibraryUpgrade recipe, IFocusGroup focuses) {
		builder.addRecipeArrowWidget().setPosition(22, TOP + 1);
		String[] lvl = recipe.level().split("/");
		boolean modifier = lvl.length > 1 && lvl[1].equals("1");
		boolean empowered = recipe.id().contains("_empower_");
		builder.addText(Component.literal(recipe.icon().getHoverName().getString()), WIDTH - TEXT_X, 10)
			.setColor(Theme.rgb(modifier ? 0xFFAA00AA : 0xFF00AA00))
			.setPosition(TEXT_X, 1);
		String sub = modifier ? "Modifier" : (empowered ? "Empowered - " : "Level ") + recipe.level();
		builder.addText(Component.literal(sub), WIDTH - TEXT_X, 10)
			.setColor(Theme.rgb(0xFF555555))
			.setPosition(TEXT_X, 11);
	}

	@Override
	public Identifier getIdentifier(LibraryUpgrade recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, "library/" + recipe.id());
	}
}
