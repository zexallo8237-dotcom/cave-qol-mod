package caveqol.client.jei;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * Un upgrade della Enchant Library con tutti i suoi livelli (riga "libnode"):
 * scheda che si apre cliccando l'icona dell'upgrade.
 *
 * @param id       "&lt;enchant&gt;_&lt;upgrade&gt;"
 * @param modifier true per i mega nodi (un solo livello)
 * @param tomes    il tomo di ogni livello, con la quantità
 * @param tree     nome dell'albero (es. "Helmet")
 * @param icon     icona del nodo
 */
public record LibraryNode(String id, boolean modifier, List<ItemStack> tomes, String tree, ItemStack icon) {
}
