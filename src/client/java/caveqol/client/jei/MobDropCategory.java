package caveqol.client.jei;

import caveqol.client.CaveQol;

import java.util.ArrayList;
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
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

/**
 * Drop dei mob dei minerali, come nel Mob Index: nodo e mob → risorsa (100%) e
 * drop rari. Accanto agli slot ci sono i valori del mob comune, nei tooltip
 * quelli di ogni rarità.
 */
public class MobDropCategory implements IRecipeCategory<MobDrop> {
	public static final IRecipeType<MobDrop> TYPE =
		IRecipeType.create(JeiRecipes.NAMESPACE, "mob_drops", MobDrop.class);

	private static final int TOP = 11;
	private static final int MOB_X = 20;
	private static final int ARROW_X = 43;
	private static final int OUTPUT_X = 72;
	/** Il drop raro sta accanto alla risorsa, con a destra la sua percentuale. */
	private static final int RARE_X = OUTPUT_X + 56;
	private static final int MAX_RARE = 1;
	private static final int WIDTH = RARE_X + 48;
	/** Riga delle statistiche: icona 9x9 e valore, con la tooltip. */
	private static final int INFO_Y = TOP + 18 + 8;
	private static final int HEIGHT = INFO_Y + 10;

	private final IDrawable icon;
	private final IDrawable health;
	private final IDrawable spawn;
	private final IDrawable damage;
	private final IDrawable xp;

	public MobDropCategory(IGuiHelper guiHelper) {
		this.icon = guiHelper.createDrawableItemLike(Items.ZOMBIE_HEAD);
		this.health = small(guiHelper, "mob_health");
		this.spawn = small(guiHelper, "mob_spawn");
		this.damage = small(guiHelper, "mob_damage");
		this.xp = small(guiHelper, "mob_xp");
	}

	private static IDrawable small(IGuiHelper guiHelper, String name) {
		return guiHelper.drawableBuilder(
				Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/jei/" + name + ".png"), 0, 0, 9, 9)
			.setTextureSize(9, 9)
			.build();
	}

	@Override
	public IRecipeType<MobDrop> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		return Component.literal("Mob Drops");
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
	public void setRecipe(IRecipeLayoutBuilder builder, MobDrop recipe, IFocusGroup focuses) {
		long start = System.nanoTime();
		// nei tooltip le righe vuote sono uno spazio, perché JEI scarta le righe ""
		builder.addInputSlot(1, TOP + 1)
			.setStandardSlotBackground()
			.addItemStacks(recipe.blocks())
			.addRichTooltipCallback((view, tooltip) -> {
				tooltip.add(Component.literal(" "));
				tooltip.add(Component.literal("Mining this node can spawn a " + recipe.name()).withStyle(ChatFormatting.GRAY));
				tooltip.add(Component.literal("Spawn Chance: " + recipe.spawnChance()).withStyle(ChatFormatting.YELLOW));
				tooltip.add(note("☠ Mob Spawn Chance increases it"));
			});

		builder.addInputSlot(MOB_X + 1, TOP + 1)
			.setStandardSlotBackground()
			.add(recipe.icon())
			.addRichTooltipCallback((view, tooltip) -> {
				tooltip.add(Component.literal("Damage: " + recipe.damage() + "❤").withStyle(ChatFormatting.GRAY));
				tooltip.add(Component.literal(" "));
				for (MobDrop.Rarity r : recipe.rarities()) {
					tooltip.add(rarityLine(r, r.chance() + " - " + r.health() + "❤, " + r.xp() + " XP"));
				}
			});

		builder.addOutputSlot(OUTPUT_X + 1, TOP + 1)
			.setStandardSlotBackground()
			.add(recipe.mainDrop())
			.addRichTooltipCallback((view, tooltip) -> {
				tooltip.add(Component.literal(" "));
				tooltip.add(Component.literal("Drop: 100%").withStyle(ChatFormatting.YELLOW));
				for (MobDrop.Rarity r : recipe.rarities()) {
					tooltip.add(rarityLine(r, "x" + r.min() + "-" + r.max()));
				}
				tooltip.add(note("☘ Mining Fortune multiplies it"));
			});

		List<MobDrop.RareDrop> rare = recipe.rare();
		for (int i = 0; i < rare.size() && i < MAX_RARE; i++) {
			MobDrop.RareDrop drop = rare.get(i);
			builder.addOutputSlot(RARE_X + 1, TOP + 1)
				.setStandardSlotBackground()
				.add(drop.item())
				.addRichTooltipCallback((view, tooltip) -> {
					tooltip.add(Component.literal(" "));
					tooltip.add(Component.literal("Dropped by " + recipe.name()).withStyle(ChatFormatting.YELLOW));
					for (int r = 0; r < recipe.rarities().size() && r < drop.chances().size(); r++) {
						tooltip.add(chanceLine(recipe.rarities().get(r), drop.chances().get(r)));
					}
				});
		}
		JeiTiming.layout(System.nanoTime() - start);
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, MobDrop recipe, IFocusGroup focuses) {
		builder.addText(Component.literal(recipe.name()).withStyle(Theme.c(ChatFormatting.DARK_GRAY)), WIDTH, 10)
			.setPosition(0, 0);
		builder.addRecipeArrowWidget().setPosition(ARROW_X, TOP + 10);

		MobDrop.Rarity first = recipe.rarities().getFirst();
		MobDrop.Rarity last = recipe.rarities().getLast();
		ChatFormatting gray = Theme.c(ChatFormatting.DARK_GRAY);
		builder.addText(Component.literal("x" + first.min() + "-" + first.max()).withStyle(gray), 34, 10)
			.setPosition(OUTPUT_X + 21, TOP + 5);
		List<MobDrop.RareDrop> rare = recipe.rare();
		if (!rare.isEmpty() && !rare.getFirst().chances().isEmpty()) {
			String c = rare.getFirst().chances().getFirst();
			int cut = c.indexOf('>');
			builder.addText((cut < 0 ? Component.literal(c).withStyle(gray)
					: Component.literal(c.substring(cut + 1)).withStyle(Theme.c(ChatFormatting.DARK_AQUA))), WIDTH - RARE_X - 21, 10)
				.setPosition(RARE_X + 21, TOP + 5);
		}

		int x = 0;
		List<Component> hp = new ArrayList<>();
		hp.add(Component.literal("Health").withStyle(ChatFormatting.RED));
		hp.add(Component.literal("Depends on the rarity of the mob").withStyle(ChatFormatting.GRAY));
		hp.add(Component.literal(" "));
		for (MobDrop.Rarity r : recipe.rarities()) {
			hp.add(rarityLine(r, r.health() + "❤"));
		}
		x = stat(builder, health, x, first.health() + "-" + last.health(), hp);

		List<Component> sp = new ArrayList<>();
		sp.add(Component.literal("Spawn Chance").withStyle(ChatFormatting.YELLOW));
		sp.add(Component.literal("Chance for each node you mine").withStyle(ChatFormatting.GRAY));
		sp.add(Component.literal(" "));
		sp.add(Component.literal("When it spawns, its rarity is:").withStyle(ChatFormatting.GRAY));
		for (MobDrop.Rarity r : recipe.rarities()) {
			sp.add(rarityLine(r, r.chance()));
		}
		sp.add(Component.literal(" "));
		sp.add(note("☠ Mob Spawn Chance increases it"));
		x = stat(builder, spawn, x, recipe.spawnChance(), sp);

		List<Component> dmg = List.of(
			Component.literal("Damage").withStyle(ChatFormatting.RED),
			Component.literal(recipe.damage() + "❤ to players for each hit").withStyle(ChatFormatting.GRAY),
			Component.literal("The same for every rarity").withStyle(ChatFormatting.GRAY));
		x = stat(builder, damage, x, recipe.damage(), dmg);

		List<Component> orbs = new ArrayList<>();
		orbs.add(Component.literal("XP Orbs").withStyle(ChatFormatting.GREEN));
		orbs.add(Component.literal("Vanilla exp when you kill it").withStyle(ChatFormatting.GRAY));
		orbs.add(Component.literal(" "));
		for (MobDrop.Rarity r : recipe.rarities()) {
			orbs.add(rarityLine(r, r.xp() + " XP"));
		}
		orbs.add(Component.literal(" "));
		orbs.add(note("Experienced and Scholar increase it"));
		stat(builder, xp, x, first.xp() + "-" + last.xp() + " XP", orbs);
	}

	/** Icona e valore nella riga delle statistiche; restituisce dove inizia la prossima. */
	private static int stat(IRecipeExtrasBuilder builder, IDrawable icon, int x, String value, List<Component> tooltip) {
		int w = Minecraft.getInstance().font.width(value);
		builder.addDrawableWidget(icon).setPosition(x, INFO_Y);
		builder.addText(Component.literal(value).withStyle(Theme.c(ChatFormatting.DARK_GRAY)), w + 2, 10)
			.setPosition(x + 11, INFO_Y + 1);
		builder.addTooltipArea(x, INFO_Y, w + 12, 10).setTooltip(tooltip);
		return x + w + 21;
	}

	@Override
	public Identifier getIdentifier(MobDrop recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, "mob/" + recipe.drop());
	}

	/** "Uncommon: testo", con il nome nel colore della rarità */
	private static MutableComponent rarityLine(MobDrop.Rarity rarity, String text) {
		String name = rarity.name().substring(0, 1).toUpperCase(Locale.ROOT) + rarity.name().substring(1);
		return Component.literal(name + ": ").withStyle(MiningDropCategory.rarityColor(rarity.name()))
			.append(Component.literal(text).withStyle(ChatFormatting.GRAY));
	}

	/** "Rare: 10%", o con la Magic Find del giocatore "Rare: 10% ➜ 11% ✯" (dal server "10%>11%") */
	private static MutableComponent chanceLine(MobDrop.Rarity rarity, String chance) {
		int cut = chance.indexOf('>');
		if (cut < 0) {
			return rarityLine(rarity, chance);
		}
		return rarityLine(rarity, chance.substring(0, cut) + " ➜ ")
			.append(Component.literal(chance.substring(cut + 1) + " ✯").withStyle(ChatFormatting.AQUA));
	}

	private static Component note(String text) {
		return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY);
	}
}
