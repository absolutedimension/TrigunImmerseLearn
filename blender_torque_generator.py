import bpy
import math
import os

# --- Configuration ---
EXPORT_DIR = "/Users/deepakkumarrai/Documents/MetaSpatialSDKTest/app/src/main/assets"

if not os.path.exists(EXPORT_DIR):
    os.makedirs(EXPORT_DIR)

def clear_scene():
    """Delete all existing objects and clear data from the scene."""
    bpy.ops.object.select_all(action='SELECT')
    bpy.ops.object.delete()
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

def create_arrow(name, color_hex, length=1.0, direction="Z", origin_at_tail=True):
    """Create a 3D arrow facing a specific direction."""
    shaft_rad = 0.02
    head_rad = 0.06
    head_len = 0.15
    shaft_len = length - head_len

    # If origin_at_tail, the cylinder base is at Z=0. Otherwise it's centered.
    if origin_at_tail:
        bpy.ops.mesh.primitive_cylinder_add(radius=shaft_rad, depth=shaft_len, location=(0, 0, shaft_len/2))
    else:
        bpy.ops.mesh.primitive_cylinder_add(radius=shaft_rad, depth=shaft_len, location=(0, 0, 0))
        
    shaft = bpy.context.active_object
    shaft.name = f"{name}_shaft"

    if origin_at_tail:
        bpy.ops.mesh.primitive_cone_add(radius1=head_rad, depth=head_len, location=(0, 0, shaft_len + head_len/2))
    else:
        bpy.ops.mesh.primitive_cone_add(radius1=head_rad, depth=head_len, location=(0, 0, shaft_len/2 + head_len/2))
        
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

    # Let default be Z. Rotate as needed.
    if direction == "X":
        arrow.rotation_euler = (0, math.radians(90), 0)
    elif direction == "-X":
        arrow.rotation_euler = (0, math.radians(-90), 0)
    elif direction == "Y":
        arrow.rotation_euler = (math.radians(-90), 0, 0)
    elif direction == "-Y":
        arrow.rotation_euler = (math.radians(90), 0, 0)
    elif direction == "-Z":
        arrow.rotation_euler = (math.radians(180), 0, 0)

    bpy.ops.object.transform_apply(location=False, rotation=True, scale=False)
    return arrow


def create_rigid_rod(name, color_hex, length=1.0):
    """Create a rod consisting of a pivot sphere and a cylindrical body."""
    # Pivot
    pivot_rad = 0.06
    bpy.ops.mesh.primitive_uv_sphere_add(radius=pivot_rad, location=(0, 0, 0))
    pivot = bpy.context.active_object
    pivot.name = f"{name}_pivot"
    
    mat_pivot = create_emission_material(f"Mat_{name}_pivot", "#FFFFFF")
    pivot.data.materials.append(mat_pivot)
    
    # Rod body (extending along +X relative to local, let's keep it +X)
    rod_rad = 0.03
    bpy.ops.mesh.primitive_cylinder_add(radius=rod_rad, depth=length, location=(length/2, 0, 0))
    # It is oriented along Z by default, we need it along X
    rod = bpy.context.active_object
    rod.rotation_euler = (0, math.radians(90), 0)
    bpy.ops.object.transform_apply(rotation=True)
    
    rod.name = f"{name}_body"
    mat_rod = create_emission_material(f"Mat_{name}_rod", color_hex)
    rod.data.materials.append(mat_rod)
    
    # End cap (to mark where force is applied)
    cap_rad = 0.04
    bpy.ops.mesh.primitive_uv_sphere_add(radius=cap_rad, location=(length, 0, 0))
    cap = bpy.context.active_object
    cap.name = f"{name}_cap"
    cap.data.materials.append(mat_pivot)
    
    # Join
    bpy.ops.object.select_all(action='DESELECT')
    pivot.select_set(True)
    rod.select_set(True)
    cap.select_set(True)
    bpy.context.view_layer.objects.active = pivot
    bpy.ops.object.join()
    
    result = bpy.context.active_object
    result.name = name
    return result

# ==================================================
# 1. Generate Rigid Rod (phy03_rod.glb)
# ==================================================
print("Generating rigid rod...")
clear_scene()
rod = create_rigid_rod("phy03_rod", "#CCCCCC", length=1.0)
rod.select_set(True)
export_glb("phy03_rod.glb")

# ==================================================
# 2. Generate Moment Arm Arrow r (phy03_arrow_r.glb)
# ==================================================
print("Generating moment arm arrow...")
clear_scene()
# This points from pivot (0,0,0) to tip (1,0,0). So direction is X.
arrow_r = create_arrow("phy03_arrow_r", "#FFD700", length=1.0, direction="X")
arrow_r.select_set(True)
export_glb("phy03_arrow_r.glb")

# ==================================================
# 3. Generate Applied Force Arrow F (phy03_arrow_f.glb)
# ==================================================
print("Generating force arrow...")
clear_scene()
# Force could be in Y-Z plane. Let's make it point along +Y.
# The tip should probably be relative to origin since we will assemble it in Kotlin, 
# but wait! Kotlin sets all to origin, then translates/rotates them. 
# It's easier if it's authored at origin pointing Y.
arrow_f = create_arrow("phy03_arrow_f", "#FF4444", length=1.0, direction="Y")
arrow_f.select_set(True)
export_glb("phy03_arrow_f.glb")

# ==================================================
# 4. Generate Torque Arrow (phy03_arrow_tau.glb)
# ==================================================
print("Generating torque arrow...")
clear_scene()
# Torque will be perpendicular to both (say, +Z).
arrow_tau = create_arrow("phy03_arrow_tau", "#00FFFF", length=1.0, direction="Z")
arrow_tau.select_set(True)
export_glb("phy03_arrow_tau.glb")

print("\n✅ All Torque GLB assets generated!")
