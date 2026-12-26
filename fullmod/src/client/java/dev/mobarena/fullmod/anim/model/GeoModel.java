package dev.mobarena.fullmod.anim.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parsed immutable skeletal geometry holding root bones, topological bone ordering,
 * flat {@code Map<String, GeoBone>} lookup, and texture dimensions.
 */
public final class GeoModel {
    private final String identifier;
    private final int textureWidth;
    private final int textureHeight;
    private final List<GeoBone> roots;
    private final List<GeoBone> topologicalBones;
    private final Map<String, GeoBone> bonesByName;

    public GeoModel(String identifier, int textureWidth, int textureHeight, List<GeoBone> allBones) {
        this.identifier = identifier == null ? "geometry.unknown" : identifier;
        this.textureWidth = Math.max(1, textureWidth);
        this.textureHeight = Math.max(1, textureHeight);

        Map<String, GeoBone> map = new LinkedHashMap<>();
        for (GeoBone bone : allBones) {
            map.put(bone.name(), bone);
        }

        List<GeoBone> rootList = new ArrayList<>();
        for (GeoBone bone : map.values()) {
            String pName = bone.parentName();
            if (pName != null && !pName.isEmpty() && map.containsKey(pName) && !pName.equals(bone.name())) {
                map.get(pName).attachChild(bone);
            } else {
                rootList.add(bone);
            }
        }

        List<GeoBone> topo = new ArrayList<>(map.size());
        for (GeoBone root : rootList) {
            collectTopological(root, topo);
        }

        this.roots = Collections.unmodifiableList(rootList);
        this.topologicalBones = Collections.unmodifiableList(topo);
        this.bonesByName = Collections.unmodifiableMap(map);
    }

    private static void collectTopological(GeoBone node, List<GeoBone> out) {
        out.add(node);
        for (GeoBone child : node.children()) {
            collectTopological(child, out);
        }
    }

    public String identifier() { return identifier; }
    public int textureWidth() { return textureWidth; }
    public int textureHeight() { return textureHeight; }
    public List<GeoBone> roots() { return roots; }
    public List<GeoBone> bones() { return topologicalBones; }
    public Map<String, GeoBone> boneMap() { return bonesByName; }
    public GeoBone bone(String name) { return bonesByName.get(name); }
    public boolean hasBone(String name) { return bonesByName.containsKey(name); }

    /** Collects a bone and all of its descendants — ideal for data-driven upper-body / limb bone masks. */
    public Set<String> collectSubtree(String ancestorName) {
        Set<String> result = new LinkedHashSet<>();
        GeoBone start = bonesByName.get(ancestorName);
        if (start != null) {
            collectSubtreeNames(start, result);
        }
        return result;
    }

    private static void collectSubtreeNames(GeoBone node, Set<String> out) {
        out.add(node.name());
        for (GeoBone child : node.children()) {
            collectSubtreeNames(child, out);
        }
    }
}
