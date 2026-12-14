package net.slabrealms;

import org.bukkit.entity.Player;

interface Bedrock {
    /** Returns false if the player should get the normal inventory menu. */
    boolean send(Player p, Menu menu);
}
