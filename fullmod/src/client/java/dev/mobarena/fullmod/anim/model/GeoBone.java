package dev.mobarena.fullmod.anim.model;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hierarchical skeletal bone node storing bind-pose pivot (in Bedrock pixel units, {@code +Y} up),
 * bind rotation (degrees), child bones, attached {@link GeoCube}s, and optional named locators.
 */
public final class GeoBone {
    private final String name;
    private final String parentName;
    private final Vec3 pivot;
    private final Vec3 bindRotationDeg;
    private final boolean mirror;
    private final boolean locator;
    private final List<GeoCube> cubes;
    private final Map<String, Vec3> locators;
    private final List<GeoBone> children = new ArrayList<>();
    private GeoBone parent;

    public GeoBone(String name, String parentName, Vec3 pivot, Vec3 bindRotationDeg,
                   boolean mirror, boolean locator, List<GeoCube> cubes, Map<String, Vec3> locators) {
        this.name = name;
        this.parentName = parentName;
        this.pivot = pivot == null ? Vec3.ZERO : pivot;
        this.bindRotationDeg = bindRotationDeg == null ? Vec3.ZERO : bindRotationDeg;
        this.mirror = mirror;
        this.locator = locator || (cubes == null || cubes.isEmpty()) && (locators != null && !locators.isEmpty());
        this.cubes = cubes == null ? List.of() : List.copyOf(cubes);
        this.locators = locators == null || locators.isEmpty()
                ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(locators));
    }

    void attachChild(GeoBone child) {
        child.parent = this;
        this.children.add(child);
    }

    public String name() { return name; }
    public String parentName() { return parentName; }
    public GeoBone parent() { return parent; }
    public Vec3 pivot() { return pivot; }
    public Vec3 bindRotationDeg() { return bindRotationDeg; }
    public boolean mirror() { return mirror; }
    public boolean isLocator() { return locator; }
    public List<GeoCube> cubes() { return cubes; }
    public Map<String, Vec3> locators() { return locators; }
    public List<GeoBone> children() { return Collections.unmodifiableList(children); }
}
