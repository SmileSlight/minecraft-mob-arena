package dev.mobarena.fullmod.server;

/** Simulate release at world tick 105; exercise both sides of every cancel boundary. */
public final class BeeStingRecoveryFixture {
    public static void main(String[] args) {
        var recovery = new BeeStingRecovery();
        StringBuilder log = new StringBuilder();
        recovery.begin(105, 41);
        require(recovery.serial() == 41 && recovery.movementLocked(105));
        require(recovery.intercept(105, 0, () -> log.append("Q"), () -> log.append("q")));
        require(recovery.intercept(107, 1, () -> log.append("W"), () -> log.append("w")));
        recovery.tick(107);
        require(log.toString().equals("q") && !recovery.canFollow(107, 1));
        recovery.tick(108);
        require(log.toString().equals("qW") && recovery.canFollow(108, 1));
        require(!recovery.canFollow(110, -1) && recovery.movementLocked(110));
        require(recovery.intercept(110, 0, () -> log.append("E"), () -> log.append("e")));
        require(log.toString().equals("qWe"));
        require(recovery.canFollow(111, -1) && !recovery.movementLocked(111));
        require(!recovery.expired(117) && recovery.expired(118));

        recovery.begin(205, 42);
        require(recovery.intercept(207, -1, () -> log.append("A"), () -> log.append("a")));
        recovery.tick(208);
        require(log.toString().equals("qWe"));
        recovery.tick(211);
        recovery.tick(212);
        require(log.toString().equals("qWeA"));

        recovery.begin(305, 43);
        recovery.intercept(305, 1, () -> log.append("W"), () -> log.append("w"));
        recovery.cancelBuffered(1);
        recovery.tick(308);
        recovery.begin(405, 44);
        recovery.intercept(406, 0, () -> log.append("Q"), () -> log.append("q"));
        recovery.end();
        recovery.tick(411);
        require(recovery.serial() == 0 && log.toString().equals("qWeAwq"));
        System.out.println("Bee sting recovery windows, input replacement, cancellation and cleanup passed");
    }

    private static void require(boolean value) {
        if (!value) throw new AssertionError();
    }
}
