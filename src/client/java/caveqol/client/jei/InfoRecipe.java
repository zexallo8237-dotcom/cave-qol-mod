package caveqol.client.jei;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * Una "ricetta" delle categorie generiche (riga "info" del server): caselle in
 * entrata, caselle in uscita e righe di testo con i codici colore &amp;.
 *
 * @param category id della categoria (InfoCategory.DEFS)
 * @param id       id unico nella categoria
 */
public record InfoRecipe(String category, String id, List<Slot> inputs, List<Slot> outputs, List<String> lines) {

	/**
	 * @param stacks oggetti che si alternano nella casella
	 * @param tips   righe aggiunte alla tooltip
	 */
	public record Slot(List<ItemStack> stacks, List<String> tips) {
	}
}
