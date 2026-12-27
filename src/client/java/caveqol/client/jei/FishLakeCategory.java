package caveqol.client.jei;

import java.util.List;

import caveqol.client.CaveMap;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

/** Scheda di un lago (versione C scelta dall'utente): mappa con la nebbia a sinistra, pesci a destra. */
public class FishLakeCategory implements IRecipeCategory<FishLake> {
	public static final IRecipeType<FishLake> TYPE = IRecipeType.create(JeiRecipes.NAMESPACE, "fishing", FishLake.class);

	private static final int WIDTH = 226;
	private static final int MAP = 122;
	private static final int MAP_Y = 24;
	private static final int LIST_X = MAP + 8;
	private static final int LIST_Y = 13;
	private static final int ROW = 19;

	private final IDrawable icon;

	public FishLakeCategory(IGuiHelper guiHelper) {
		this.icon = guiHelper.createDrawableItemLike(Items.FISHING_ROD);
	}

	@Override
	public IRecipeType<FishLake> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		return Component.literal("Fishing");
	}

	@Override
	public int getWidth() {
		return WIDTH;
	}

	@Override
	public int getHeight() {
		return LIST_Y + 7 * ROW;
	}

	@Override
	public IDrawable getIcon() {
		return icon;
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, FishLake recipe, IFocusGroup focuses) {
		List<FishLake.Catch> list = recipe.catches();
		for (int i = 0; i < list.size() && i < 7; i++) {
			FishLake.Catch c = list.get(i);
			builder.addOutputSlot(LIST_X + 1, LIST_Y + i * ROW + 1)
				.setStandardSlotBackground()
				.add(c.stack())
				.addRichTooltipCallback((view, tooltip) -> {
					tooltip.add(Component.literal(" "));
					tooltip.add(Component.literal("Chance: " + c.chance() + " without bonuses").withStyle(ChatFormatting.YELLOW));
					tooltip.add(Component.literal("+" + c.xp() + " Fishing XP").withStyle(ChatFormatting.AQUA));
				});
		}
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, FishLake recipe, IFocusGroup focuses) {
		builder.addText(Component.literal(recipe.name()).withStyle(s -> s.withBold(true)), MAP, 10)
			.setColor(Theme.rgb(0xFF000000 | recipe.color()))
			.setPosition(0, 1);
		builder.addText(Component.literal("Needs Fishing Power " + recipe.power()), MAP + 6, 10)
			.setColor(Theme.rgb(0xFF555555))
			.setPosition(0, 12);
		for (int i = 0; i < recipe.catches().size() && i < 7; i++) {
			FishLake.Catch c = recipe.catches().get(i);
			builder.addText(Component.literal(c.stack().getHoverName().getString()), WIDTH - LIST_X - 21, 10)
				.setColor(Theme.dark() ? 0xFFFFFFFF : 0xFF303030)
				.setPosition(LIST_X + 21, LIST_Y + i * ROW);
			builder.addText(Component.literal(c.chance()), WIDTH - LIST_X - 21, 10)
				.setColor(Theme.rgb(0xFF555555))
				.setPosition(LIST_X + 21, LIST_Y + i * ROW + 9);
		}
	}

	@Override
	public void draw(FishLake recipe, IRecipeSlotsView slots, GuiGraphicsExtractor g, double mouseX, double mouseY) {
		int h = Math.round(MAP * 572f / 620f);
		g.fill(0, MAP_Y, MAP + 2, MAP_Y + h + 2, 0xFF5C5C68);
		CaveMap.lake(g, 1, MAP_Y + 1, MAP, recipe.id());
	}

	@Override
	public Identifier getIdentifier(FishLake recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, "fishing/" + recipe.id());
	}
}
