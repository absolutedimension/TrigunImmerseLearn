import bpy
import os
import math
import mathutils

# Output directory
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

def make_sphere(name, radius, location, material=None):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=radius, location=location)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    # Smooth shading
    for poly in obj.data.polygons:
        poly.use_smooth = True
    return obj

def make_cylinder(name, radius, depth, location, rot=(0,0,0), material=None):
    bpy.ops.mesh.primitive_cylinder_add(radius=radius, depth=depth, location=location, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    # Smooth shading
    for poly in obj.data.polygons:
        poly.use_smooth = True
    return obj

def make_plane(name, size, location, material=None):
    bpy.ops.mesh.primitive_plane_add(size=size, location=location)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    # Rotate 90 on Y
    obj.rotation_euler = (0, math.radians(90), 0)
    return obj

# Materials
mat_carbon = create_material("Carbon", 0.2, 0.2, 0.2)
mat_oxygen = create_material("Oxygen", 0.8, 0.1, 0.1)
mat_hydrogen = create_material("Hydrogen", 0.9, 0.9, 0.9)
mat_nitrogen = create_material("Nitrogen", 0.1, 0.1, 0.8)
mat_chlorine = create_material("Chlorine", 0.1, 0.8, 0.1)
mat_fluorine = create_material("Fluorine", 0.5, 0.8, 0.1)
mat_bond = create_material("Bond", 0.6, 0.6, 0.6)
mat_mirror = create_material("Mirror", 0.5, 0.8, 1.0, 0.4, True)
mat_lobe = create_material("Lobe", 0.5, 0.7, 0.9, 0.8, True)

# --- CHM_1: Stereochemistry ---
def build_chiral_molecule(is_left=True):
    cleanup()
    center = make_sphere("C", 0.2, (0,0,0), mat_carbon)
    
    # Tetrahedral angle ~109.5
    # Vectors from center
    v1 = (0, 0, 0.6)
    v2 = (0.56, 0, -0.2)
    v3 = (-0.28, 0.48, -0.2)
    v4 = (-0.28, -0.48, -0.2)
    
    if not is_left:
        # Mirror on X plane
        v3 = (0.28, 0.48, -0.2)
        v4 = (0.28, -0.48, -0.2)
        v2 = (-0.56, 0, -0.2)
    
    make_sphere("A1", 0.15, v1, mat_oxygen)
    make_sphere("A2", 0.15, v2, mat_chlorine)
    make_sphere("A3", 0.15, v3, mat_hydrogen)
    make_sphere("A4", 0.15, v4, mat_nitrogen)
    
    # Create simple rods to them
    def make_rod(v):
        dist = math.sqrt(v[0]**2 + v[1]**2 + v[2]**2)
        mid = (v[0]/2, v[1]/2, v[2]/2)
        pitch = math.atan2(math.sqrt(v[0]**2 + v[1]**2), v[2])
        yaw = math.atan2(v[1], v[0])
        # To align cylinder with vector
        obj = make_cylinder("B", 0.05, dist, mid, material=mat_bond)
        # Point towards vector
        vec = mathutils.Vector(v)
        rot_quat = vec.to_track_quat('Z', 'Y')
        obj.rotation_euler = rot_quat.to_euler()

    make_rod(v1)
    make_rod(v2)
    make_rod(v3)
    make_rod(v4)
    
    bpy.ops.object.select_all(action='SELECT')
    export_glb("chm01_molecule_l.glb" if is_left else "chm01_molecule_r.glb")

build_chiral_molecule(True)
build_chiral_molecule(False)

cleanup()
make_plane("Mirror", 2.0, (0,0,0), mat_mirror)
export_glb("chm01_mirror.glb")

# --- CHM_2: VSEPR ---
def build_vsepr(name, config):
    cleanup()
    center = make_sphere("C", 0.2, (0,0,0), mat_carbon if config != 'water' else mat_oxygen)
    
    if config == 'tetra': # CH4
        v1 = (0, 0, 0.6); v2 = (0.56, 0, -0.2); v3 = (-0.28, 0.48, -0.2); v4 = (-0.28, -0.48, -0.2)
        atoms = [v1, v2, v3, v4]
        lobes = []
    elif config == 'bent': # water (H2O)
        v1 = (0.3, 0, -0.4); v2 = (-0.3, 0, -0.4)
        atoms = [v1, v2]
        lobes = [(0, 0.4, 0.4), (0, -0.4, 0.4)]
    elif config == 'pyramidal': # NH3
        v1 = (0.4, 0, -0.3); v2 = (-0.2, 0.35, -0.3); v3 = (-0.2, -0.35, -0.3)
        atoms = [v1, v2, v3]
        lobes = [(0, 0, 0.5)]
    elif config == 'planar': # BF3
        v1 = (0, 0.6, 0); v2 = (0.52, -0.3, 0); v3 = (-0.52, -0.3, 0)
        atoms = [v1, v2, v3]
        lobes = []
        
    for v in atoms:
        make_sphere("H", 0.15, v, mat_hydrogen)
        dist = math.sqrt(v[0]**2 + v[1]**2 + v[2]**2)
        mid = (v[0]/2, v[1]/2, v[2]/2)
        rod = make_cylinder("B", 0.05, dist, mid, material=mat_bond)
        rod.rotation_euler = mathutils.Vector(v).to_track_quat('Z','Y').to_euler()
        
    for v in lobes:
        lobe = make_sphere("Lobe", 0.25, v, mat_lobe) # simplified lobe
        # scale it along the vector direction to look like an orbital
        lobe.scale = (0.5, 0.5, 1.5)
        lobe.rotation_euler = mathutils.Vector(v).to_track_quat('Z','Y').to_euler()

    bpy.ops.object.select_all(action='SELECT')
    export_glb(name)

build_vsepr("chm02_vsepr_tet.glb", 'tetra')
build_vsepr("chm02_vsepr_ben.glb", 'bent')
build_vsepr("chm02_vsepr_pyr.glb", 'pyramidal')
build_vsepr("chm02_vsepr_tri.glb", 'planar')

# --- CHM_3: Orbital Shapes ---
cleanup()
make_sphere("s_orbital", 0.5, (0,0,0), mat_lobe)
bpy.ops.object.select_all(action='SELECT')
export_glb("chm03_orb_s.glb")

cleanup()
p1 = make_sphere("p_lobe1", 0.3, (0, 0, 0.3), mat_lobe)
p1.scale = (0.8, 0.8, 1.5)
p2 = make_sphere("p_lobe2", 0.3, (0, 0, -0.3), mat_nitrogen) # diff color for phase
p2.scale = (0.8, 0.8, 1.5)
bpy.ops.object.select_all(action='SELECT')
export_glb("chm03_orb_p.glb")

cleanup()
for pos, phase in [((0.3, 0.3, 0), True), ((-0.3, -0.3, 0), True), ((0.3, -0.3, 0), False), ((-0.3, 0.3, 0), False)]:
    d = make_sphere("d", 0.2, pos, mat_lobe if phase else mat_nitrogen)
    d.scale = (1.5, 1.5, 0.5)
    d.rotation_euler = (0,0,math.radians(45)) if pos[0]*pos[1] > 0 else (0,0,math.radians(-45))

bpy.ops.object.select_all(action='SELECT')
export_glb("chm03_orb_d.glb")

# --- CHM_4: SN2 Backside attack ---
cleanup()
# Nucleophile alone
make_sphere("Nuc", 0.25, (0,0,0), mat_oxygen)
bpy.ops.object.select_all(action='SELECT')
export_glb("chm04_sn2_nuc.glb")

cleanup()
# Target
center = make_sphere("C", 0.2, (0,0,0), mat_carbon)
v1 = (0.5, 0, 0)
v2 = (-0.2, 0.4, 0)
v3 = (-0.2, -0.2, 0.35)
v4 = (-0.2, -0.2, -0.35)
make_sphere("LG", 0.25, v1, mat_chlorine) # Leaving group
make_sphere("H1", 0.15, v2, mat_hydrogen)
make_sphere("H2", 0.15, v3, mat_hydrogen)
make_sphere("H3", 0.15, v4, mat_hydrogen)
def quick_bond(v):
    dist = math.sqrt(v[0]**2 + v[1]**2 + v[2]**2)
    mid = (v[0]/2, v[1]/2, v[2]/2)
    rod = make_cylinder("B", 0.05, dist, mid, material=mat_bond)
    rod.rotation_euler = mathutils.Vector(v).to_track_quat('Z','Y').to_euler()
for v in [v1,v2,v3,v4]: quick_bond(v)
bpy.ops.object.select_all(action='SELECT')
export_glb("chm04_sn2_target.glb")

cleanup()
# Transition state
center = make_sphere("C", 0.2, (0,0,0), mat_carbon)
make_sphere("Nuc_ts", 0.25, (-0.6, 0, 0), mat_oxygen)
make_sphere("LG_ts", 0.25, (0.6, 0, 0), mat_chlorine)
make_sphere("H1", 0.15, (0, 0.4, 0), mat_hydrogen)
make_sphere("H2", 0.15, (0, -0.2, 0.35), mat_hydrogen)
make_sphere("H3", 0.15, (0, -0.2, -0.35), mat_hydrogen)
for v in [(-0.6,0,0),(0.6,0,0),(0,0.4,0),(0,-0.2,0.35),(0,-0.2,-0.35)]: quick_bond(v)
bpy.ops.object.select_all(action='SELECT')
export_glb("chm04_sn2_ts.glb")

cleanup()
# Product (Inverted)
center = make_sphere("C", 0.2, (0,0,0), mat_carbon)
v1 = (-0.5, 0, 0) # Nuc now attached
v2 = (0.2, 0.4, 0) # H flipped
v3 = (0.2, -0.2, 0.35)
v4 = (0.2, -0.2, -0.35)
make_sphere("Nuc_prod", 0.25, v1, mat_oxygen) 
make_sphere("H1", 0.15, v2, mat_hydrogen)
make_sphere("H2", 0.15, v3, mat_hydrogen)
make_sphere("H3", 0.15, v4, mat_hydrogen)
for v in [v1,v2,v3,v4]: quick_bond(v)
bpy.ops.object.select_all(action='SELECT')
export_glb("chm04_sn2_product.glb")

print("All Chemistry GLBs generated successfully!")
