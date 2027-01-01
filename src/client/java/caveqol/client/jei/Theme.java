package caveqol.client.jei;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Optional;
import caveqol.client.JeiTheme;
import caveqol.client.MenuTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

/**
 * Colori delle scritte nelle schede: sul nostro server dipendono dallo stile scelto
 * (JeiTheme), altrove dallo sfondo di JEI (resource pack "dark mode").
 */
public final class Theme {
	private static Boolean dark;

	private Theme() {}

	/** Da chiamare dopo ogni ricaricamento delle risorse. */
	public static void reset() {
		dark = null;
	}

	public static boolean dark() {
		if (MenuTheme.on()) {
			return JeiTheme.dark();
		}
		if (dark == null) {
			dark = detect();
		}
		return dark;
	}

	private static boolean detect() {
		try {
			Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(
				Identifier.fromNamespaceAndPath("jei", "textures/gui/sprites/single_recipe_background.png"));
			if (res.isEmpty()) {
				return false;
			}
			try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
				int c = img.getPixel(img.getWidth() / 2, img.getHeight() / 2);
				int sum = (c & 0xFF) + ((c >> 8) & 0xFF) + ((c >> 16) & 0xFF);
				return sum / 3 < 128;
			}
		} catch (Exception e) {
			return false;
		}
	}

	/** Colore di un formato della chat, schiarito sullo sfondo scuro. */
	public static ChatFormatting c(ChatFormatting f) {
		if (!dark()) {
			return f;
		}
		return switch (f) {
			case BLACK -> ChatFormatting.WHITE;
			case DARK_GRAY -> ChatFormatting.GRAY;
			case DARK_BLUE -> ChatFormatting.BLUE;
			case DARK_GREEN -> ChatFormatting.GREEN;
			case DARK_AQUA -> ChatFormatting.AQUA;
			case DARK_RED -> ChatFormatting.RED;
			case DARK_PURPLE -> ChatFormatting.LIGHT_PURPLE;
			default -> f;
		};
	}

	/** Colore ARGB, schiarito sullo sfondo scuro. */
	public static int rgb(int color) {
		if (!dark()) {
			return color;
		}
		return switch (color) {
			case 0xFF555555, 0xFF404040, 0xFF000000 -> 0xFFAAAAAA;
			case 0xFF00AA00 -> 0xFF55FF55;
			case 0xFFAA00AA -> 0xFFFF55FF;
			default -> color;
		};
	}

	/** Codici § in un testo: quelli scuri diventano chiari sullo sfondo scuro, e al contrario. */
	public static String codes(String s) {
		boolean dark = dark();
		StringBuilder out = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char ch = s.charAt(i);
			out.append(ch);
			if (ch == '§' && i + 1 < s.length()) {
				char k = Character.toLowerCase(s.charAt(++i));
				out.append(!dark ? switch (k) {
					case 'f' -> '0';
					case '7' -> '8';
					case '9' -> '1';
					case 'a' -> '2';
					case 'b' -> '3';
					case 'c' -> '4';
					case 'd' -> '5';
					case 'e' -> '6';
					default -> k;
				} : switch (k) {
					case '0' -> 'f';
					case '8' -> '7';
					case '1' -> '9';
					case '2' -> 'a';
					case '3' -> 'b';
					case '4' -> 'c';
					case '5' -> 'd';
					default -> k;
				});
			}
		}
		return out.toString();
	}

	/** Colore di base delle scritte senza codici. */
	public static int base() {
		return dark() ? 0xFFDDDDDD : 0xFF000000;
	}
}
