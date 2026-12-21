package lightborn.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Builds the mythology creatures' models (2026-12-22) with up as up: a box is given by its lowest corner, in the
 * creature's own units, measured from its part's pivot, front toward -z. The same numbers lay out a colossus's solid
 * body on the server, so what you see and what you stand on are one set of coordinates. Every box takes its skin from
 * one tile of the atlas (four tiles a row), and a box too big for its tile fails at once instead of wearing its
 * neighbour's skin.
 */
final class ModelKit {
    static final int COLUMNS = 4;

    private final float k;
    private final int tileW, tileH, rows;
    private final MeshDefinition mesh = new MeshDefinition();
    /** The whole creature, standing on the ground at 0. */
    final PartDefinition figure;

    /** {@code k} texture pixels to one of the model's units; the renderer scales the model by 16 / k. */
    ModelKit(float k, int tileW, int tileH, int rows) {
        this.k = k;
        this.tileW = tileW;
        this.tileH = tileH;
        this.rows = rows;
        figure = mesh.getRoot().addOrReplaceChild("figure", CubeListBuilder.create(), PartPose.offset(0, 24, 0));
    }

    PartDefinition pivot(PartDefinition parent, String name, double x, double y, double z) {
        return pivot(parent, name, x, y, z, 0, 0, 0);
    }

    PartDefinition pivot(
            PartDefinition parent, String name, double x, double y, double z, double xr, double yr, double zr) {
        return parent.addOrReplaceChild(
                name,
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(
                        (float) x * k, (float) -y * k, (float) z * k, (float) xr, (float) yr, (float) zr));
    }

    void box(PartDefinition p, String name, int tile, double x, double y, double z, double w, double h, double d) {
        if (2 * (w + d) * k > tileW + .01 || (h + d) * k > tileH + .01)
            throw new IllegalStateException(
                    name + " needs " + 2 * (w + d) * k + " by " + (h + d) * k + " of a " + tileW + " by " + tileH);
        p.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .texOffs(tile % COLUMNS * tileW, tile / COLUMNS * tileH)
                        .addBox(
                                (float) x * k,
                                (float) -(y + h) * k,
                                (float) z * k,
                                (float) w * k,
                                (float) h * k,
                                (float) d * k),
                PartPose.ZERO);
    }

    /** A box split across its width into as many pieces as its tile needs. */
    void wide(PartDefinition p, String name, int tile, double x, double y, double z, double w, double h, double d) {
        int n = (int) Math.ceil(w / (tileW / (2.0 * k) - d));
        for (int i = 0; i < n; i++) box(p, name + i, tile, x + w * i / n, y, z, w / n, h, d);
    }

    /**
     * A round slab: {@code n} strips through its middle make a {@code 2n}-sided disc. Each strip lies a hair above the
     * last, or their tops would flicker through one another.
     */
    void disc(PartDefinition p, String name, int tile, double r, double y, double h, int n) {
        double half = r * Math.sin(Math.PI / (2 * n)), deep = r * Math.cos(Math.PI / (2 * n));
        for (int i = 0; i < n; i++) {
            var strip = pivot(p, name + i, 0, y, 0, 0, i * Math.PI / n, 0);
            box(strip, "slab", tile, -half, -i * .04, -deep, 2 * half, h + i * .08, 2 * deep);
        }
    }

    /** The {@code n} children named {@code name0}, {@code name1} and on. */
    static ModelPart[] many(ModelPart parent, String name, int n) {
        var parts = new ModelPart[n];
        for (int i = 0; i < n; i++) parts[i] = parent.getChild(name + i);
        return parts;
    }

    LayerDefinition bake() {
        return LayerDefinition.create(mesh, tileW * COLUMNS, tileH * rows);
    }
}
