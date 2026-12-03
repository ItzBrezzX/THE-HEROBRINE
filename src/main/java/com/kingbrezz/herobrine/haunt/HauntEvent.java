package com.kingbrezz.herobrine.haunt;

/**
 * Everything the director can do to a player.
 * weight = how likely it is to be picked, unlockMinutes = play time (since joining) before it can happen.
 * Weight 0 = only reachable through /herobrine.
 */
public enum HauntEvent {
    WATCH(34, 0),       // Herobrine stands far away and stares
    AMBIENT(22, 0),     // drone / heartbeat / whisper / bell / distant scream somewhere near
    CAVE_SFX(14, 0),    // random cave sound effect (only fires while the player is in a cave)
    FOOTSTEPS(10, 2),   // steps approaching from behind you, then silence
    TORCHES(14, 5),     // torches/lanterns near you silently disappear
    KNOCK(8, 5),        // three knocks from somewhere close
    CHAT(6, 8),         // "<Herobrine> ..." in chat
    FAKE_JOIN(5, 8),    // "Herobrine joined the game"
    BREATH(6, 10),      // breathing right behind you
    DOORS(8, 10),       // a door nearby opens by itself
    HOUSE_DOORS(10, 6), // (only in a house) doors open and shut by themselves, a few in a row
    HOUSE_GLASS(8, 8),  // (only in a house) a window breaks by itself
    FAKE_MOB(8, 12),    // a creeper hiss / zombie groan right behind you, but nothing is there
    TIME(7, 14),        // daylight suddenly turns into night (3x as likely while you are in a house)
    THUNDER(6, 14),     // distant thunder under a clear sky
    STALK(10, 16),      // he follows you, only moving while you look away
    DARKNESS(6, 18),    // the lights go out
    BEHIND(10, 18),     // he is right behind you; turn around and... jumpscare
    FAKE_ERROR(4, 22),  // fake "The Herobrine has stopped working" dialog
    RUSH(6, 35),        // he sprints at you through walls
    MINE_AMBUSH(0, 0),  // arms the mining ambush: the next straight tunnel you dig gets him behind the wall (test)
    JUMPSCARE(0, 0);    // only the screen + scream (test)

    public final int weight;
    public final int unlockMinutes;

    HauntEvent(int weight, int unlockMinutes) {
        this.weight = weight;
        this.unlockMinutes = unlockMinutes;
    }
}
