package caveqol.client.jei;

import net.minecraft.world.item.ItemStack;

/**
 * Un livello di un upgrade della Enchant Library (enchant_library.sk): il tomo
 * da donare e l'icona dell'upgrade.
 *
 * @param id    "&lt;enchant&gt;_&lt;upgrade&gt;_&lt;livello&gt;"
 * @param tome  il tomo, con la quantità richiesta
 * @param icon  libro con nome e descrizione dell'upgrade
 * @param level "1/2"
 */
public record LibraryUpgrade(String id, ItemStack tome, ItemStack icon, String level) {
}
