package dev.mobarena.combat.api;

@FunctionalInterface
public interface Registration extends AutoCloseable {
    Registration EMPTY = () -> {};

    @Override
    void close();
}
