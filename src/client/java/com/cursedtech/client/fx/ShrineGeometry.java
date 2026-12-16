package com.cursedtech.client.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** The shrine asset uses indexed triangles with packed float positions and linear UNORM16 paint. */
final class ShrineGeometry {
    record Part(float[] position, float[] uv, int[] color, int[] triangles) {}
    record Model(Part pavilion, Part mandible) {}

    static Model read(byte[] file) {
        ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        if (data.getInt() != 0x46546c67 || data.getInt() != 2 || data.getInt() != file.length)
            throw new IllegalArgumentException("Invalid shrine GLB header");
        byte[] json = new byte[data.getInt()];
        if (data.getInt() != 0x4e4f534a) throw new IllegalArgumentException("Missing JSON chunk");
        data.get(json);
        JsonObject doc = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        int length = data.getInt();
        if (data.getInt() != 0x004e4942 || data.remaining() != length)
            throw new IllegalArgumentException("Invalid shrine binary chunk");
        ByteBuffer bin = data.slice().order(ByteOrder.LITTLE_ENDIAN);
        Part pavilion = null, mandible = null;
        for (var entry : doc.getAsJsonArray("meshes")) {
            JsonObject mesh = entry.getAsJsonObject();
            JsonObject primitive = mesh.getAsJsonArray("primitives").get(0).getAsJsonObject();
            JsonObject attrs = primitive.getAsJsonObject("attributes");
            ByteBuffer xyz = attribute(doc, bin, attrs.get("POSITION").getAsInt(), 5126, "VEC3", 12);
            ByteBuffer rgb = attribute(doc, bin, attrs.get("COLOR_0").getAsInt(), 5123, "VEC4", 8);
            ByteBuffer uv = attribute(doc, bin, attrs.get("TEXCOORD_0").getAsInt(), 5126, "VEC2", 8);
            ByteBuffer ix = attribute(doc, bin, primitive.get("indices").getAsInt(), 5125, "SCALAR", 4);
            float[] positions = new float[xyz.remaining() / 4];
            xyz.asFloatBuffer().get(positions);
            float[] texCoords = new float[uv.remaining() / 4];
            uv.asFloatBuffer().get(texCoords);
            int[] colors = new int[rgb.remaining() / 8];
            if (positions.length != colors.length * 3 || texCoords.length != colors.length * 2)
                throw new IllegalArgumentException("Mismatched shrine attributes");
            for (int i = 0; i < colors.length; i++) {
                colors[i] = 0xff000000 | srgb(rgb.getShort()) << 16 | srgb(rgb.getShort()) << 8 | srgb(rgb.getShort());
                rgb.getShort(); // Both parts are opaque.
            }
            int[] indices = new int[ix.remaining() / 4];
            ix.asIntBuffer().get(indices);
            if (indices.length % 3 != 0) throw new IllegalArgumentException("Incomplete face");
            for (int i : indices) if (i < 0 || i >= colors.length) throw new IllegalArgumentException("Face index");
            Part part = new Part(positions, texCoords, colors, indices);
            switch (mesh.get("name").getAsString()) {
                case "Pavilion" -> pavilion = part;
                case "Mandible" -> mandible = part;
            }
        }
        if (pavilion == null || mandible == null) throw new IllegalArgumentException("Missing shrine part");
        return new Model(pavilion, mandible);
    }

    private static ByteBuffer attribute(JsonObject doc, ByteBuffer bin, int id, int component, String type, int stride) {
        JsonArray accessors = doc.getAsJsonArray("accessors");
        JsonObject a = accessors.get(id).getAsJsonObject();
        if (a.get("componentType").getAsInt() != component || !type.equals(a.get("type").getAsString()))
            throw new IllegalArgumentException("Unsupported shrine attribute " + id);
        JsonObject view = doc.getAsJsonArray("bufferViews").get(a.get("bufferView").getAsInt()).getAsJsonObject();
        int size = Math.multiplyExact(a.get("count").getAsInt(), stride);
        if (size != view.get("byteLength").getAsInt()) throw new IllegalArgumentException("Attribute size");
        return bin.slice(view.get("byteOffset").getAsInt(), size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static int srgb(short channel) {
        double linear = Short.toUnsignedInt(channel) / 65535.0;
        return (int)Math.round(255 * (linear <= .0031308 ? 12.92 * linear : 1.055 * Math.pow(linear, 1 / 2.4) - .055));
    }
}
