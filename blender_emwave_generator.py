import bpy
import math
import os

# --- Configuration ---
EXPORT_DIR = "/Users/deepakkumarrai/Documents/MetaSpatialSDKTest/app/src/main/assets"

if not os.path.exists(EXPORT_DIR):
    os.makedirs(EXPORT_DIR)

def clear_scene():
    """Delete all existing objects in the scene."""
    bpy.ops.object.select_all(action='SELECT')
    bpy.ops.object.delete()
    # Also clear orphan data
    for block in bpy.data.meshes:
        if block.users == 0:
            bpy.data.meshes.remove(block)
    for block in bpy.data.materials:
        if block.users == 0:
            bpy.data.materials.remove(block)

def create_emission_material(name, hex_color, alpha=1.0):
    """Create a glowing emission material compatible with GLTF export."""
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()

    node_bsdf = nodes.new(type='ShaderNodeBsdfPrincipled')
    node_out = nodes.new(type='ShaderNodeOutputMaterial')

    h = hex_color.lstrip('#')
    rgb = tuple(int(h[i:i+2], 16)/255.0 for i in (0, 2, 4))
    rgba = (rgb[0], rgb[1], rgb[2], alpha)

    node_bsdf.inputs['Base Color'].default_value = rgba
    node_bsdf.inputs['Emission Color'].default_value = rgba
    node_bsdf.inputs['Emission Strength'].default_value = 3.0
    node_bsdf.inputs['Alpha'].default_value = alpha

    if alpha < 1.0:
        mat.blend_method = 'BLEND' if hasattr(mat, 'blend_method') else None

    links.new(node_bsdf.outputs['BSDF'], node_out.inputs['Surface'])
    return mat

def export_glb(filename):
    """Export selected objects to GLB."""
    filepath = os.path.join(EXPORT_DIR, filename)
    bpy.ops.export_scene.gltf(
        filepath=filepath,
        export_format='GLB',
        use_selection=True,
        export_apply=True,
        export_materials='EXPORT'
    )
    print(f"Exported: {filepath}")

def create_arrow(name, color_hex, length=1.0, direction="Z"):
    """Create a 3D arrow facing a specific direction."""
    shaft_rad = 0.02
    head_rad = 0.06
    head_len = 0.15
    shaft_len = length - head_len

    bpy.ops.mesh.primitive_cylinder_add(radius=shaft_rad, depth=shaft_len, location=(0, 0, shaft_len/2))
    shaft = bpy.context.active_object
    shaft.name = f"{name}_shaft"

    bpy.ops.mesh.primitive_cone_add(radius1=head_rad, depth=head_len, location=(0, 0, shaft_len + head_len/2))
    head = bpy.context.active_object
    head.name = f"{name}_head"

    bpy.ops.object.select_all(action='DESELECT')
    shaft.select_set(True)
    head.select_set(True)
    bpy.context.view_layer.objects.active = shaft
    bpy.ops.object.join()

    arrow = bpy.context.active_object
    arrow.name = name

    mat = create_emission_material(f"Mat_{name}", color_hex)
    arrow.data.materials.append(mat)

    if direction == "X":
        arrow.rotation_euler = (0, math.radians(90), 0)
    elif direction == "Y":
        arrow.rotation_euler = (math.radians(-90), 0, 0)
    elif direction == "-X":
        arrow.rotation_euler = (0, math.radians(-90), 0)
    elif direction == "-Z":
        arrow.rotation_euler = (math.radians(180), 0, 0)

    bpy.ops.object.transform_apply(location=False, rotation=True, scale=False)
    return arrow


def create_sinusoidal_wave(name, color_hex, amplitude=0.4, wavelength=1.5, num_periods=2, 
                            oscillation_plane="XZ", resolution=200):
    """
    Create a beautiful sinusoidal wave as a ribbon/mesh strip.
    
    oscillation_plane: 
      - "XZ" means wave propagates along X, oscillates in Z (E-field)
      - "XY" means wave propagates along X, oscillates in Y (B-field)
    """
    import bmesh
    
    total_length = wavelength * num_periods
    ribbon_half_width = 0.015  # Thin ribbon
    
    # Create mesh
    mesh = bpy.data.meshes.new(name)
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    
    bm = bmesh.new()
    
    # Generate two rows of vertices (top and bottom of ribbon) along the sine wave
    verts_top = []
    verts_bot = []
    
    for i in range(resolution + 1):
        t = i / resolution
        x = t * total_length - total_length / 2  # Center at origin
        phase = (2 * math.pi * num_periods) * t
        wave_val = amplitude * math.sin(phase)
        
        if oscillation_plane == "XZ":
            # E-field: oscillates in Z, ribbon width in Y
            top = bm.verts.new((x, ribbon_half_width, wave_val))
            bot = bm.verts.new((x, -ribbon_half_width, wave_val))
        else:  # "XY"
            # B-field: oscillates in Y, ribbon width in Z
            top = bm.verts.new((x, wave_val, ribbon_half_width))
            bot = bm.verts.new((x, wave_val, -ribbon_half_width))
        
        verts_top.append(top)
        verts_bot.append(bot)
    
    bm.verts.ensure_lookup_table()
    
    # Create faces between consecutive vertex pairs
    for i in range(resolution):
        bm.faces.new([verts_top[i], verts_top[i+1], verts_bot[i+1], verts_bot[i]])
    
    bm.to_mesh(mesh)
    bm.free()
    mesh.update()
    
    # Apply material
    mat = create_emission_material(f"Mat_{name}", color_hex, alpha=0.85)
    obj.data.materials.append(mat)
    
    bpy.context.view_layer.objects.active = obj
    obj.select_set(True)
    
    return obj


def create_wave_with_field_lines(name, color_hex, amplitude=0.4, wavelength=1.5, 
                                  num_periods=2, oscillation_plane="XZ", resolution=200):
    """
    Create a sinusoidal wave ribbon PLUS small perpendicular arrows (field lines) 
    along the wave to show field direction at each point — much more visually rich.
    """
    import bmesh
    
    total_length = wavelength * num_periods
    objects = []
    
    # 1. Create the main wave ribbon
    wave_obj = create_sinusoidal_wave(
        name=name, color_hex=color_hex, amplitude=amplitude,
        wavelength=wavelength, num_periods=num_periods,
        oscillation_plane=oscillation_plane, resolution=resolution
    )
    objects.append(wave_obj)
    
    # 2. Create small field-line arrows at intervals along the wave
    num_arrows = 40  # Arrows spread across the wave
    shaft_rad = 0.006
    
    arrow_mat = create_emission_material(f"Mat_{name}_arrows", color_hex, alpha=0.7)
    
    for i in range(num_arrows + 1):
        t = i / num_arrows
        x = t * total_length - total_length / 2
        phase = (2 * math.pi * num_periods) * t
        wave_val = amplitude * math.sin(phase)
        
        # Arrow length proportional to field value at this point
        arrow_len = abs(wave_val)
        if arrow_len < 0.01:
            continue
            
        # Direction: sign of the wave value
        sign = 1.0 if wave_val >= 0 else -1.0
        
        # Create a thin cylinder as the field line
        bpy.ops.mesh.primitive_cylinder_add(
            radius=shaft_rad, 
            depth=arrow_len,
            location=(0, 0, 0)
        )
        line = bpy.context.active_object
        line.name = f"{name}_line_{i}"
        
        if oscillation_plane == "XZ":
            # Field lines point in Z direction
            line.location = (x, 0, sign * arrow_len / 2)
        else:
            # Field lines point in Y direction
            line.rotation_euler = (math.radians(90), 0, 0)
            bpy.ops.object.transform_apply(rotation=True)
            line.location = (x, sign * arrow_len / 2, 0)
        
        line.data.materials.append(arrow_mat)
        objects.append(line)
    
    # Select all and join
    bpy.ops.object.select_all(action='DESELECT')
    for obj in objects:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = objects[0]
    bpy.ops.object.join()
    
    result = bpy.context.active_object
    result.name = name
    return result


# ==================================================
# 1. Generate E-Field Wave (phy02_ewave)
# ==================================================
print("Generating E-field wave...")
clear_scene()

ewave = create_wave_with_field_lines(
    name="phy02_ewave",
    color_hex="#FF4444",       # Red for E-field
    amplitude=0.4,
    wavelength=1.5,
    num_periods=2,
    oscillation_plane="XZ",   # E oscillates vertically (Z)
    resolution=200
)

bpy.ops.object.select_all(action='DESELECT')
ewave.select_set(True)
export_glb("phy02_ewave.glb")

# ==================================================
# 2. Generate B-Field Wave (phy02_bwave)
# ==================================================
print("Generating B-field wave...")
clear_scene()

bwave = create_wave_with_field_lines(
    name="phy02_bwave",
    color_hex="#4488FF",       # Blue for B-field
    amplitude=0.4,
    wavelength=1.5,
    num_periods=2,
    oscillation_plane="XY",   # B oscillates horizontally (Y)
    resolution=200
)

bpy.ops.object.select_all(action='DESELECT')
bwave.select_set(True)
export_glb("phy02_bwave.glb")

# ==================================================
# 3. Generate Propagation Direction Arrow (phy02_arrow_k)
# ==================================================
print("Generating propagation arrow (k)...")
clear_scene()

k_arrow = create_arrow("phy02_arrow_k", "#FFD700", length=1.2, direction="X")

# Add a small label sphere at origin to mark the center
bpy.ops.mesh.primitive_uv_sphere_add(radius=0.04, location=(0, 0, 0))
origin_sphere = bpy.context.active_object
origin_sphere.name = "phy02_origin"
mat_white = create_emission_material("Mat_Origin_White", "#FFFFFF")
origin_sphere.data.materials.append(mat_white)

# Select both for export
bpy.ops.object.select_all(action='DESELECT')
k_arrow.select_set(True)
origin_sphere.select_set(True)
bpy.context.view_layer.objects.active = k_arrow
bpy.ops.object.join()
result = bpy.context.active_object
result.select_set(True)
export_glb("phy02_arrow_k.glb")

print("\n✅ All 3 EM Wave GLB assets generated!")
