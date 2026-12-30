package caveqol.client.jei;

import caveqol.client.CaveQol;
import caveqol.client.VaultData;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Griglia 3x3 con la quantità per casella, freccia, risultato e requisito sotto. */
public class SkriptCraftingCategory implements IRecipeCategory<SkriptRecipe> {
	public static final IRecipeType<SkriptRecipe> TYPE =
		IRecipeType.create(JeiRecipes.NAMESPACE, "crafting", SkriptRecipe.class);

	private static final int GRID = 54;
	private static final int ARROW_X = 61;
	private static final int OUTPUT_X = 95;
	private static final int WIDTH = 120;
	private static final int HEIGHT = 56;

	/** Pulsante "craft" sotto la freccia: slot con l'icona del crafting table. */
	private static final int BUTTON_X = ARROW_X + 3;
	private static final int BUTTON_Y = 37;

	/** Lucchetto rosso (9x12) sull angolo in basso a destra del risultato (versione B scelta dall utente) se la ricetta non è ancora sbloccata. */
	private static final int LOCK_W = 9;
	private static final int LOCK_H = 12;
	private static final int LOCK_X = OUTPUT_X + 18 - LOCK_W + 3;
	private static final int LOCK_Y = (GRID - 16) / 2 + 9;

	private final IDrawable icon;
	private final IDrawable buttonBackground;
	private final IDrawable lock;

	public SkriptCraftingCategory(IGuiHelper guiHelper) {
		this.icon = guiHelper.createDrawableItemLike(Items.CRAFTING_TABLE);
		this.buttonBackground = guiHelper.getSlotDrawable();
		this.lock = guiHelper.drawableBuilder(
				Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/jei/lock.png"), 0, 0, LOCK_W, LOCK_H)
			.setTextureSize(LOCK_W, LOCK_H)
			.build();
	}

	@Override
	public IRecipeType<SkriptRecipe> getRecipeType() {
		return TYPE;
	}

	@Override
	public Component getTitle() {
		return Component.literal("Server Crafting");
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
	public void setRecipe(IRecipeLayoutBuilder builder, SkriptRecipe recipe, IFocusGroup focuses) {
		long start = System.nanoTime();
		for (int i = 0; i < 9; i++) {
			int x = (i % 3) * 18 + 1;
			int y = (i / 3) * 18 + 1;
			var slot = builder.addInputSlot(x, y).setStandardSlotBackground();
			ItemStack stack = recipe.cells().get(i);
			if (!stack.isEmpty()) {
				slot.add(stack);
			}
		}
		builder.addOutputSlot(OUTPUT_X, (GRID - 16) / 2)
			.setOutputSlotBackground()
			.add(recipe.result());
		JeiTiming.layout(System.nanoTime() - start);
	}

	@Override
	public void createRecipeExtras(IRecipeExtrasBuilder builder, SkriptRecipe recipe, IFocusGroup focuses) {
		builder.addRecipeArrowWidget().setPosition(ARROW_X, (GRID - 17) / 2);
		// con i PV aperti si crafta lì, con il + di JEI
		if (!VaultData.canCraft()) {
			builder.addDrawableWidget(buttonBackground).setPosition(BUTTON_X - 1, BUTTON_Y - 1);
			builder.addDrawableWidget(icon).setPosition(BUTTON_X, BUTTON_Y);
			builder.addTooltipArea(BUTTON_X - 1, BUTTON_Y - 1, 18, 18).setTooltip(List.of(
				Component.literal("Click to craft!").withStyle(ChatFormatting.YELLOW),
				Component.literal("Opens the recipe on the server").withStyle(ChatFormatting.GRAY)
			));
			builder.addInputHandler(new CraftButton(recipe.id()));
		}
		// requisito: il server lo manda solo se il giocatore non ha ancora sbloccato la ricetta
		if (!recipe.requirement().isEmpty()) {
			builder.addDrawableWidget(lock).setPosition(LOCK_X, LOCK_Y);
			if (recipe.link().isEmpty()) {
				builder.addTooltipArea(LOCK_X, LOCK_Y, LOCK_W, LOCK_H).setTooltip(List.of(
					Component.literal(recipe.requirement()).withStyle(ChatFormatting.RED)
				));
			} else {
				builder.addTooltipArea(LOCK_X, LOCK_Y, LOCK_W, LOCK_H).setTooltip(List.of(
					Component.literal(recipe.requirement()).withStyle(ChatFormatting.RED),
					Component.literal("Click to see what it unlocks").withStyle(ChatFormatting.YELLOW)
				));
				builder.addInputHandler(new LockButton(recipe.link()));
			}
		}
	}

	/** Clic sinistro sul pulsante: /viewrecipe <id> apre la schermata "Recipe" di crafting.sk (con Supercraft). */
	private record CraftButton(String recipeId) implements IJeiInputHandler {
		@Override
		public ScreenRectangle getArea() {
			return new ScreenRectangle(BUTTON_X - 1, BUTTON_Y - 1, 18, 18);
		}

		@Override
		public boolean handleInput(double mouseX, double mouseY, IJeiUserInput input) {
			InputConstants.Key key = input.getKey();
			if (key.getType() != InputConstants.Type.MOUSE || key.getValue() != 0) {
				return false;
			}
			if (!input.isSimulate()) {
				Minecraft mc = Minecraft.getInstance();
				ClientPacketListener connection = mc.getConnection();
				if (connection != null) {
					mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
					connection.sendCommand("viewrecipe " + recipeId);
				}
			}
			return true;
		}
	}

	/** Clic sinistro sul lucchetto: apre la scheda (Collections o Skill Levels) che sblocca la ricetta. */
	private record LockButton(String link) implements IJeiInputHandler {
		@Override
		public ScreenRectangle getArea() {
			return new ScreenRectangle(LOCK_X, LOCK_Y, LOCK_W, LOCK_H);
		}

		@Override
		public boolean handleInput(double mouseX, double mouseY, IJeiUserInput input) {
			InputConstants.Key key = input.getKey();
			if (key.getType() != InputConstants.Type.MOUSE || key.getValue() != 0) {
				return false;
			}
			if (!input.isSimulate()) {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
				SkriptJeiPlugin.openInfo(link);
			}
			return true;
		}
	}

	@Override
	public Identifier getIdentifier(SkriptRecipe recipe) {
		return Identifier.fromNamespaceAndPath(JeiRecipes.NAMESPACE, recipe.id());
	}
}
