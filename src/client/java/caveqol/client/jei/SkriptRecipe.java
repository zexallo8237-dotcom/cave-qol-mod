package caveqol.client.jei;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * Una ricetta di crafting.sk.
 *
 * @param id          id della ricetta in Skript (es. "enchanted_cobblestone")
 * @param cells       le 9 caselle della griglia, riga per riga (ItemStack.EMPTY = vuota),
 *                    con la quantità richiesta come count
 * @param result      il risultato, con la quantità come count
 * @param requirement testo del requisito (es. "Requires Mining II"), vuoto se non c'è
 * @param link        scheda aperta dal clic sul lucchetto: "&lt;categoria&gt; &lt;id&gt;", vuoto se non c'è
 */
public record SkriptRecipe(String id, List<ItemStack> cells, ItemStack result, String requirement, String link) {
}
