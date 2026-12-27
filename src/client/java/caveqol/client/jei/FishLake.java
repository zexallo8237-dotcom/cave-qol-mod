package caveqol.client.jei;

import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * Un lago con quello che ci si pesca (riga "fishlake", solo i laghi già scoperti).
 *
 * @param id    copper, prismarine o dark: anche il nome del disegno textures/map/lake_&lt;id&gt;.png
 * @param power Fishing Power che serve
 */
public record FishLake(String id, String name, int color, int power, List<Catch> catches) {
	/** @param chance senza bonus, già scritta ("45%") */
	public record Catch(ItemStack stack, String chance, String xp) {
	}
}
