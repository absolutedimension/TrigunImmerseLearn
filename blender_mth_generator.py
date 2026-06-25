import bpy
import os
import math
import mathutils

output_dir = "/Users/deepakkumarrai/Documents/MetaSpatialSDKTest/app/src/main/assets/"
os.makedirs(output_dir, exist_ok=True)

def cleanup():
    bpy.ops.object.select_all(action='SELECT')
    bpy.ops.object.delete()

def create_material(name, r, g, b, a=1.0, is_transparent=False):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs['Base Color'].default_value = (r, g, b, 1)
        if hasattr(bsdf.inputs, 'Alpha'):
            bsdf.inputs['Alpha'].default_value = a
    if is_transparent:
        mat.blend_method = 'BLEND'
    return mat

def export_glb(filename):
    filepath = os.path.join(output_dir, filename)
    bpy.ops.export_scene.gltf(filepath=filepath, export_format='GLB', use_selection=True)

def make_plane(name, size, location, rot=(0,0,0), material=None):
    bpy.ops.mesh.primitive_plane_add(size=size, location=location, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    return obj

def make_cylinder(name, radius, depth, location, rot=(0,0,0), material=None):
    bpy.ops.mesh.primitive_cylinder_add(radius=radius, depth=depth, location=location, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    for poly in obj.data.polygons: poly.use_smooth = True
    return obj

def make_sphere(name, radius, location, material=None):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=radius, location=location)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    for poly in obj.data.polygons: poly.use_smooth = True
    return obj

mat_plane1 = create_material("Plane1", 0.3, 0.6, 1.0, 0.5, True)
mat_plane2 = create_material("Plane2", 1.0, 0.4, 0.4, 0.5, True)
mat_line = create_material("Line", 1.0, 1.0, 1.0)
mat_point = create_material("Point", 1.0, 0.0, 0.0)

# MTH_1: Distance from point to plane
cleanup()
make_plane("BasePlane", 3.0, (0,0,0), material=mat_plane1)
make_sphere("TargetPoint", 0.1, (0, 0.5, 1.0), mat_point)
make_cylinder("DistanceLine", 0.02, 1.0, (0, 0.25, 0.5), rot=(0, math.radians(90), 0), material=mat_line) # Just a vertical line down to plane
bpy.ops.object.select_all(action='SELECT')
export_glb("mth01_point_plane.glb")

# MTH_1: Intersecting Planes
cleanup()
make_plane("Plane1", 3.0, (0,0,0), material=mat_plane1)
make_plane("Plane2", 3.0, (0,0,0), rot=(0, math.radians(60), 0), material=mat_plane2)
make_cylinder("IntersectionLine", 0.03, 3.0, (0,0,0), rot=(math.radians(90),0,0), material=mat_line)
bpy.ops.object.select_all(action='SELECT')
export_glb("mth01_intersect_planes.glb")

# MTH_1: Skew Lines
cleanup()
make_cylinder("Line1", 0.05, 3.0, (0, 0, 0.5), rot=(math.radians(90),0,math.radians(45)), material=mat_line)
make_cylinder("Line2", 0.05, 3.0, (0, 0, -0.5), rot=(math.radians(90),0,math.radians(-45)), material=mat_plane2)
make_cylinder("ShortestDist", 0.02, 1.0, (0,0,0), rot=(0,math.radians(90),0), material=mat_point) # red distance line connecting them at z=0
bpy.ops.object.select_all(action='SELECT')
export_glb("mth01_skew_lines.glb")

print("All Math GLBs generated successfully!")
