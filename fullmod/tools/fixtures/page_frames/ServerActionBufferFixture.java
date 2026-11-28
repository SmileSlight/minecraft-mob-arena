package dev.mobarena.fullmod.server;

/** Isolate ordering, superseded input and reentrant hand-offs without a running Minecraft server. */
public final class ServerActionBufferFixture {
    public static void main(String[] args) {
        CastRecovery action = new CastRecovery();
        StringBuilder log = new StringBuilder();
        action.begin("field",100,9,4,6,5,3,true);
        check(action.intercept(100,0,false,() -> log.append("Q"),() -> log.append("x")));
        check(log.toString().equals("x")); // Outside either buffer window.
        action.intercept(102,0,false,() -> log.append("Q"),() -> log.append("q"));
        action.intercept(103,1,true,() -> log.append("W"),() -> log.append("w"));
        action.tick(103);
        check(log.toString().equals("xq"));
        action.tick(104);
        check(log.toString().equals("xqW") && !action.canFollow(104,false));
        action.intercept(106,0,false,() -> log.append("Q"),() -> log.append("x"));
        action.intercept(107,-1,false,() -> log.append("A"),() -> log.append("a"));
        action.cancelBuffered(-1);
        action.intercept(109,2,false,() -> {
            log.append("E");
            action.begin("next",110,10,1,2,3,2,false);
        },() -> log.append("e"));
        action.tick(110);
        action.tick(110);
        check(log.toString().equals("xqWxaE") && action.serial() == 10 && action.movementLocked(111));
        check(action.canFollow(113,false) && !action.expired(115) && action.expired(116));
        action.end();
        check(action.serial() == 0 && action.canFollow(116,false));
        System.out.println("Authoritative active, recovery, tail, early dash and reentrant buffer hand-offs passed");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }
}
