package caveqol.client.jei;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Categoria generica: fino a 2 caselle in entrata, freccia, una griglia di
 * caselle in uscita e qualche riga di testo. I dati arrivano dal server
 * (righe "info", jeiExtras in jei.sk); qui solo l'aspetto di ogni categoria.
 */
public class InfoCategory implements IRecipeCategory<InfoRecipe> {

	/**
	 * @param perRow caselle in uscita per riga
	 * @param rows   righe di caselle in uscita
	 * @param lines  righe di testo sotto
	 */
	public record Def(String id, String title, Item icon, int perRow, int rows, int lines) {
	}

	public static final List<Def> DEFS = List.of(
		new Def("reforges", "Reforges", Items.ANVIL, 1, 1, 3),
		new Def("pet_hatching", "Pet Hatching", Items.ZOMBIE_SPAWN_EGG, 1, 1, 2),
		new Def("collections", "Collections", Items.PAINTING, 6, 2, 2),
		new Def("skills", "Skill Levels", Items.EXPERIENCE_BOTTLE, 6, 2, 2),
		new Def("enchants", "Enchants", Items.ENCHANTING_TABLE, 1, 1, 3),
		new Def("compactor", "Mining Compactor", Items.DROPPER, 1, 1, 2)
	);

	public static final Map<String, IRecipeType<InfoRecipe>> TYPES = new LinkedHashMap<>();

	static {
		for (Def def : DEFS) {
			TYPES.put(def.id(), IRecipeType.create(JeiRecipes.NAMESPACE, def.id(), InfoRecipe.class));
		}
	}

	private static final int TOP = 1;
	private static final int OUTPUT_X = 62;
	private static final int MIN_WIDTH = 186;
	private static final Pattern COLOR = Pattern.compile("&([0-9a-fk-orA-FK-OR])");

	private final Def def;
	private final IDrawable icon;
	private final int width;
	private final int textY;

	public InfoCategory(IGuiHelper guiHelper, Def def) {
		this.def = def;
		this.icon = guiHelper.createDrawableItemLike(def.icon());
		this.width = Math.max(MIN_WIDTH, OUTPUT_X + def.perRow() * 18);
		this.textY = TOP + Math.max(1, def.rows()) * 18 + 4;
	}

	/** Testo con i codici &amp; del server: il carattere § dà ancora i colori. */
	static Component text(String s) {
		return Component.literal(COLOR.matcher(s).replaceAll("§$1"));
	}

	@Override
	public IRecipeType<InfoRecipe> getRecipeType() {
		return TYPES.get(def.id());
	}

	@Override
	public Component getTitle() {
		return Component.literal(def.title());
	}

	@Override
	public int getWidth() {
		return width;
	}

	@Override
	public int getHeight() {
		return textY + def.lines() * 10;
	}

	@Override
	public IDrawable getIcon() {
		return icon;
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, InfoRecipe recipe, IFocusGroup focuses) {
		for (int i = 0; i < recipe.inputs().size() && i < 2; i++) {
			slot(builder.addSlot(RecipeIngredientRole.INPUT, i * 18 + 1, TOP + 1), recipe.inputs().get(i));
		}
		int max = def.perRow() * def.rows();
		for (int i = 0; i < recipe.outputs().size() && i < max; i++) {
			int x = OUTPUT_X + (i % def.perRow()) * 18 + 1;
			int y = TOP + (i / def.perRow()) * 18 + 1;
			slot(builder.addSlot(RecipeIngredientRole.OUTPUT, x, y), recipe.outputs().get(i));
		}
	}

	private static void slot(IRecipeSlotBuilder slot, InfoRecipe.Slot data) {
		slot.setStandardSlotBackground().addItemStacks(data.stacks());
		if (!data.tips().isEmpty()) {
			slot.addRichTooltipCallback((view, tooltip) -> {
				tooltip.add(Component.literal(" "));
				for (String tip : data.tips()) {
					tooltip.add(text(tip));
				}
			});
		}
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, InfoRecipe recipe, IFocusGroup focuses) {
		builder.addRecipeArrowWidget().setPosition(38, TOP + 1);
		List<FormattedText> lines = recipe.lines().stream()
			.limit(def.lines())
			.<FormattedText>map(l -> Component.literal(Theme.codes(text(l).getString())))
			.toList();
		if (!lines.isEmpty()) {
			builder.addText(lines, width, def.lines() * 10).setColor(Theme.base()).setPosition(0, textY);
		}
	}

	@Override
	public Identifier getIdentifier(InfoRecipe recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, def.id() + "/" + recipe.id());
	}
}
