package net.slabrealms;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import static net.slabrealms.SlabRealms.ui;

/** A player's sort, filter and search choices for a list menu. */
final class View {
    int sort, filter;
    String search = "";

    void searchButton(SlabRealms plugin, Player p, Menu menu, Runnable reopen) {
        menu.set(47, Menu.icon(Material.SPYGLASS, ui("gui-search", "text", search.isEmpty() ? "-" : search), ui("gui-search-help")), c -> {
            if (c.isRightClick()) {
                search = "";
                reopen.run();
            } else plugin.prompt.text(p, text -> {
                search = text.toLowerCase();
                reopen.run();
            });
        });
        menu.alternates.put(47, ui("gui-clear-search"));
    }
}
