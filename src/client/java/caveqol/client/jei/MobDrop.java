package caveqol.client.jei;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * Un mob dei minerali (mob_settings.sk): da quali nodi esce, le statistiche e il
 * loot per rarità. I valori sono quelli base, senza i bonus del giocatore.
 *
 * @param drop        chiave del drop del nodo (es. "coal"), identifica il mob
 * @param name        nome del mob (es. "Coal Zombie")
 * @param icon        icona del mob (corazza di cuoio del suo colore)
 * @param blocks      i blocchi dei nodi da cui può uscire
 * @param mainDrop    la risorsa che lascia sempre
 * @param damage      danno ai giocatori, in cuori
 * @param spawnChance probabilità di spawn per nodo minato (es. "1%")
 * @param rarities    le rarità del mob, dalla più comune
 * @param rare        i drop rari
 */
public record MobDrop(String drop, String name, ItemStack icon, List<ItemStack> blocks, ItemStack mainDrop,
		String damage, String spawnChance, List<Rarity> rarities, List<RareDrop> rare) {

	/** Una rarità del mob: probabilità, vita in cuori, exp vanilla e quantità della risorsa. */
	public record Rarity(String name, String chance, String health, String xp, String min, String max) {
	}

	/** @param chances probabilità per ogni rarità del mob, nello stesso ordine di {@link MobDrop#rarities()} */
	public record RareDrop(ItemStack item, String rarity, List<String> chances) {
	}
}
