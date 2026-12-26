package caveqol.client.jei;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * Un tipo di mining node (mining_settings.sk): i blocchi che lo formano, il suo
 * drop e i drop rari.
 *
 * @param drop     chiave del drop (es. "cobblestone"), identifica il tipo di nodo
 * @param name     nome nel Mining Index (es. "Copper Ore")
 * @param blocks   i blocchi che fanno da nodo di questo tipo
 * @param mainDrop il drop del nodo (100%)
 * @param rare     i drop rari
 * @param tier     Breaking Power richiesto
 * @param strength Block Strength (durezza)
 * @param skillXp  exp Mining per nodo
 * @param vanillaXp exp vanilla per nodo ("0" se il server non la manda)
 */
public record MiningDrop(String drop, String name, List<ItemStack> blocks, ItemStack mainDrop,
		List<RareDrop> rare, String tier, String strength, String skillXp, String vanillaXp) {

	/**
	 * @param item   l'oggetto
	 * @param oneIn  probabilità: 1 su oneIn
	 * @param rarity rarità del drop (common, uncommon, rare, epic, legendary)
	 */
	public record RareDrop(ItemStack item, double oneIn, String rarity) {
	}
}
