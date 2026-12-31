package net.bowlmc.duels.storage;

/** Duelos ganados y perdidos por un jugador. Los que acaban sin ganador no cuentan. */
public record Score(int won, int lost) {
}
