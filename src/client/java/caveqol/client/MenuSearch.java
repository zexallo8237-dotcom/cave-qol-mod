package caveqol.client;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Ricerca nei menu con la barra di JEI: gli oggetti del menu aperto che non
 * c'entrano con quello che c'è scritto diventano scuri. Valgono le regole più
 * comuni di JEI: più parole = tutte, | = oppure, - = non, # = nella descrizione.
 */
public final class MenuSearch {
	private static final boolean JEI = FabricLoader.getInstance().isModLoaded("jei");
	private static final int DARK = 0xC80C0C0F;
	private static final int FRAME = 0xFFFFE14A;

	private MenuSearch() {
	}

	/** Dopo le caselle del menu; coordinate del menu. */
	public static void draw(GuiGraphicsExtractor g, AbstractContainerMenu menu) {
		if (!JEI || !Config.get().menuSearch || !CaveQol.onCaveServer()) {
			return;
		}
		String filter = JeiLink.filter().strip().toLowerCase();
		if (filter.isEmpty()) {
			return;
		}
		g.nextStratum();
		for (Slot slot : menu.slots) {
			ItemStack stack = slot.getItem();
			if (!slot.isActive() || stack.isEmpty() || filler(stack)) {
				continue;
			}
			if (matches(stack, filter)) {
				g.outline(slot.x - 1, slot.y - 1, 18, 18, FRAME);
			} else {
				g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, DARK);
			}
		}
	}

	/** Pannelli del bordo: senza descrizione, restano come sono. */
	private static boolean filler(ItemStack stack) {
		TooltipDisplay display = stack.get(DataComponents.TOOLTIP_DISPLAY);
		return display != null && display.hideTooltip() || stack.getHoverName().getString().isBlank();
	}

	static boolean matches(ItemStack stack, String filter) {
		String name = stack.getHoverName().getString().toLowerCase();
		String lore = null;
		for (String option : filter.split("\\|")) {
			boolean all = !option.isBlank();
			for (String word : option.replace("\"", "").strip().split("\\s+")) {
				boolean not = word.startsWith("-") && word.length() > 1;
				String text = not ? word.substring(1) : word;
				boolean found;
				if (text.startsWith("#")) {
					if (lore == null) {
						lore = lore(stack);
					}
					found = lore.contains(text.substring(1));
				} else {
					found = name.contains(text);
				}
				all &= found != not;
			}
			if (all) {
				return true;
			}
		}
		return false;
	}

	private static String lore(ItemStack stack) {
		StringBuilder text = new StringBuilder();
		for (Component line : stack.getTooltipLines(Item.TooltipContext.EMPTY, Minecraft.getInstance().player, TooltipFlag.NORMAL)) {
			text.append(line.getString().toLowerCase()).append('\n');
		}
		return text.toString();
	}
}
