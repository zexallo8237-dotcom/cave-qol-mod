package caveqol.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Piccolo programma a parte (Updater): aspetta che Minecraft sia chiuso, poi mette
 * il jar nuovo al posto di quello vecchio. Con il gioco aperto non si può: Java sta
 * ancora leggendo il jar. Solo classi di Java: qui Minecraft non c'è.
 *
 * Argomenti: processo di Minecraft, jar scaricato, jar da togliere, jar da mettere.
 */
public final class ModSwap {
	public static void main(String[] args) throws Exception {
		ProcessHandle.of(Long.parseLong(args[0])).ifPresent(game -> game.onExit().join());
		Path fresh = Path.of(args[1]);
		Path old = Path.of(args[2]);
		Path target = Path.of(args[3]);
		if (!Files.exists(fresh) || !Files.exists(old)) {
			return;
		}
		// l'estensione .tmp non viene caricata: a metà copia non resta un jar rotto
		Path temp = target.resolveSibling(target.getFileName() + ".tmp");
		Files.copy(fresh, temp, StandardCopyOption.REPLACE_EXISTING);
		for (int i = 0; i < 60; i++) {
			try {
				Files.deleteIfExists(old);
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
				return;
			} catch (IOException e) {
				Thread.sleep(250);
			}
		}
		Files.deleteIfExists(temp);
	}
}
