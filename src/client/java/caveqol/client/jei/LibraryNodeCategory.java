package caveqol.client.jei;

import java.util.List;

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
 * Scheda di un upgrade della Enchant Library: il nodo, il nome intero, l'albero
 * e sotto i tomi di ogni livello in fila (versione "A" scelta dall'utente).
 */
public class LibraryNodeCategory implements IRecipeCategory<LibraryNode> {
	public static final IRecipeType<LibraryNode> TYPE =
		IRecipeType.create(JeiRecipes.NAMESPACE, "library_upgrade", LibraryNode.class);

	private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
	private static final int WIDTH = 186;
	private static final int TOMES_Y = 22;
	private static final int STEP = 22;

	private final IDrawable icon;

	public LibraryNodeCategory(IGuiHelper guiHelper) {
		this.icon = guiHelper.createDrawableItemLike(Items.CHISELED_BOOKSHELF);
	}

	@Override
	public IRecipeType<LibraryNode> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		return Component.literal("Library Upgrades");
	}

	@Override
	public int getWidth() {
		return WIDTH;
	}

	@Override
	public int getHeight() {
		return TOMES_Y + 18 + 11;
	}

	@Override
	public IDrawable getIcon() {
		return icon;
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, LibraryNode recipe, IFocusGroup focuses) {
		builder.addOutputSlot(1, 1).add(recipe.icon());
		for (int i = 0; i < recipe.tomes().size() && i < 8; i++) {
			int level = i + 1;
			builder.addInputSlot(i * STEP + 1, TOMES_Y + 1)
				.setStandardSlotBackground()
				.add(recipe.tomes().get(i))
				.addRichTooltipCallback((view, tooltip) -> {
					tooltip.add(Component.literal(" "));
					tooltip.add(Component.literal(recipe.modifier() ? "Unlock cost" : "Cost of level " + roman(level))
						.withStyle(ChatFormatting.YELLOW));
				});
		}
	}

	private static String roman(int n) {
		return n >= 1 && n <= ROMAN.length ? ROMAN[n - 1] : String.valueOf(n);
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, LibraryNode recipe, IFocusGroup focuses) {
		int color = recipe.modifier() ? 0xFFAA00AA : 0xFF00AA00;
		builder.addText(Component.literal(recipe.icon().getHoverName().getString()), WIDTH - 22, 10)
			.setColor(Theme.rgb(color))
			.setPosition(22, 2);
		String sub = recipe.tree() + " tree - " + (recipe.modifier() ? "Modifier"
			: recipe.tomes().size() + (recipe.tomes().size() == 1 ? " level" : " levels"));
		builder.addText(Component.literal(sub), WIDTH - 22, 10)
			.setColor(Theme.rgb(0xFF555555))
			.setPosition(22, 12);
		if (!recipe.modifier()) {
			for (int i = 0; i < recipe.tomes().size() && i < 8; i++) {
				builder.addText(Component.literal(roman(i + 1)), 18, 10)
					.setColor(Theme.rgb(0xFF555555))
					.setPosition(i * STEP, TOMES_Y + 19, 18, 10,
						mezz.jei.api.gui.placement.HorizontalAlignment.CENTER,
						mezz.jei.api.gui.placement.VerticalAlignment.TOP);
			}
		}
	}

	@Override
	public Identifier getIdentifier(LibraryNode recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, "library_node/" + recipe.id());
	}
}
