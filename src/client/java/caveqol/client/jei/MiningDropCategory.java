package caveqol.client.jei;

import caveqol.client.CaveQol;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Locale;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import net.minecraft.world.item.Items;

/**
 * Drop dei mining node, come nel Mining Index: blocchi del nodo → drop (100%)
 * e drop rari (probabilità nel tooltip), con Breaking Power, durezza ed exp.
 */
public class MiningDropCategory implements IRecipeCategory<MiningDrop> {
	public static final IRecipeType<MiningDrop> TYPE =
		IRecipeType.create(JeiRecipes.NAMESPACE, "mining_drops", MiningDrop.class);

	private static final int PER_ROW = 6;
	private static final int ROWS = 2;
	private static final int TOP = 11;
	private static final int OUTPUT_X = 52;
	private static final int WIDTH = OUTPUT_X + PER_ROW * 18;
	private static final int INFO_Y = TOP + ROWS * 18 + 4;
	private static final int HEIGHT = INFO_Y + 2 * 10;

	private final IDrawable icon;
	private final IDrawable slot;
	private final IDrawable miningXp;
	private final IDrawable vanillaXp;

	public MiningDropCategory(IGuiHelper guiHelper) {
		this.icon = guiHelper.createDrawableItemLike(Items.WOODEN_PICKAXE);
		this.slot = guiHelper.getSlotDrawable();
		this.miningXp = texture(guiHelper, "mining_xp");
		this.vanillaXp = texture(guiHelper, "vanilla_xp");
	}

	private static IDrawable texture(IGuiHelper guiHelper, String name) {
		return guiHelper.drawableBuilder(
				Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/jei/" + name + ".png"), 0, 0, 16, 16)
			.setTextureSize(16, 16)
			.build();
	}

	@Override
	public IRecipeType<MiningDrop> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		return Component.literal("Mining Drops");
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
	public void setRecipe(IRecipeLayoutBuilder builder, MiningDrop recipe, IFocusGroup focuses) {
		long start = System.nanoTime();
		builder.addInputSlot(1, TOP + 1)
			.setStandardSlotBackground()
			.addItemStacks(recipe.blocks())
			.addRichTooltipCallback((view, tooltip) -> {
				// riga vuota di separazione: uno spazio, perché JEI scarta le righe ""
				tooltip.add(Component.literal(" "));
				tooltip.add(Component.literal("Mining node: " + recipe.name()).withStyle(ChatFormatting.GRAY));
			});

		builder.addOutputSlot(OUTPUT_X + 1, TOP + 1)
			.setStandardSlotBackground()
			.add(recipe.mainDrop())
			.addRichTooltipCallback((view, tooltip) -> {
				tooltip.add(Component.literal(" "));
				tooltip.add(Component.literal("Drop: 100%").withStyle(ChatFormatting.YELLOW));
			});

		List<MiningDrop.RareDrop> rare = recipe.rare();
		for (int i = 0; i < rare.size() && i + 1 < PER_ROW; i++) {
			MiningDrop.RareDrop drop = rare.get(i);
			int index = i + 1;
			int x = OUTPUT_X + (index % PER_ROW) * 18 + 1;
			int y = TOP + (index / PER_ROW) * 18 + 1;
			builder.addOutputSlot(x, y)
				.setStandardSlotBackground()
				.add(drop.item())
				.addRichTooltipCallback((view, tooltip) -> {
					tooltip.add(Component.literal(" "));
					tooltip.add(Component.literal("Chance: " + chanceText(drop.oneIn())).withStyle(ChatFormatting.YELLOW));
					tooltip.add(Component.literal(drop.rarity().toUpperCase(Locale.ROOT) + " DROP")
						.withStyle(rarityColor(drop.rarity()), ChatFormatting.BOLD));
					tooltip.add(Component.literal("✯ Magic Find increases the chance").withStyle(ChatFormatting.DARK_GRAY));
				});
		}
		JeiTiming.layout(System.nanoTime() - start);
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, MiningDrop recipe, IFocusGroup focuses) {
		builder.addText(Component.literal(recipe.name()).withStyle(Theme.c(ChatFormatting.DARK_GRAY)), WIDTH, 10)
			.setPosition(0, 0);
		builder.addRecipeArrowWidget().setPosition(24, TOP + 1);
		List<FormattedText> lines = List.of(
			Component.literal("Breaking Power: " + recipe.tier()).withStyle(Theme.c(ChatFormatting.DARK_GRAY)),
			Component.literal("Block Strength: " + recipe.strength()).withStyle(Theme.c(ChatFormatting.DARK_GRAY))
		);
		builder.addText(lines, WIDTH, 20).setPosition(0, INFO_Y);
		// exp nella riga sotto i drop: stella = Mining XP, bottiglia = exp vanilla
		int y = TOP + 18;
		xpSlot(builder, miningXp, OUTPUT_X, y, recipe.skillXp(),
			Component.literal("+" + recipe.skillXp() + " Mining XP").withStyle(ChatFormatting.DARK_AQUA),
			Component.literal("Skill exp for each node").withStyle(ChatFormatting.GRAY));
		if (!recipe.vanillaXp().equals("0")) {
			xpSlot(builder, vanillaXp, OUTPUT_X + 18, y, recipe.vanillaXp(),
				Component.literal("+" + recipe.vanillaXp() + " Experience").withStyle(ChatFormatting.GREEN),
				Component.literal("Vanilla exp for each node").withStyle(ChatFormatting.GRAY));
		}
	}

	/** Casella con un'icona, il numero nell'angolo come gli oggetti e una tooltip. */
	private void xpSlot(IRecipeExtrasBuilder builder, IDrawable texture, int x, int y, String amount,
			Component title, Component info) {
		builder.addDrawableWidget(slot).setPosition(x, y);
		builder.addDrawableWidget(texture).setPosition(x + 1, y + 1);
		builder.addText(Component.literal(amount), 17, 17)
			.setColor(0xFFFFFFFF)
			.setShadow(true)
			.setPosition(x, y + 1, 17, 17, HorizontalAlignment.RIGHT, VerticalAlignment.BOTTOM);
		builder.addTooltipArea(x, y, 18, 18).setTooltip(List.of(title, info));
	}

	@Override
	public Identifier getIdentifier(MiningDrop recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, "mining/" + recipe.drop());
	}

	/** "1/300 (0.3333%)" */
	private static String chanceText(double oneIn) {
		String n = BigDecimal.valueOf(oneIn).stripTrailingZeros().toPlainString();
		BigDecimal pct = BigDecimal.valueOf(100.0 / oneIn).round(new MathContext(4)).stripTrailingZeros();
		return "1/" + n + " (" + pct.toPlainString() + "%)";
	}

	static ChatFormatting rarityColor(String rarity) {
		return switch (rarity.toLowerCase(Locale.ROOT)) {
			case "uncommon" -> ChatFormatting.GREEN;
			case "rare" -> ChatFormatting.BLUE;
			case "epic" -> ChatFormatting.DARK_PURPLE;
			case "legendary" -> ChatFormatting.GOLD;
			case "mythic" -> ChatFormatting.LIGHT_PURPLE;
			default -> ChatFormatting.WHITE;
		};
	}
}
