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

def create_emission_material(name, r, g, b, strength=2.0):
    mat = bpy.data.materials.new(name=name)
    mat.use_nodes = True
    # If using newer Blender...
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs['Emission Color'].default_value = (r,g,b,1)
        bsdf.inputs['Emission Strength'].default_value = strength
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
    for poly in obj.data.polygons: poly.use_smooth = True
    return obj

def make_cylinder(name, radius, depth, location, rot=(0,0,0), material=None):
    bpy.ops.mesh.primitive_cylinder_add(radius=radius, depth=depth, location=location, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    if material:
        obj.data.materials.append(material)
    for poly in obj.data.polygons: poly.use_smooth = True
    return obj

# Materials
mat_backbone = create_material("Backbone", 0.5, 0.5, 0.5)
mat_adenine = create_material("Adenine", 1.0, 0.2, 0.2)
mat_thymine = create_material("Thymine", 0.2, 1.0, 0.2)
mat_guanine = create_material("Guanine", 0.2, 0.2, 1.0)
mat_cytosine = create_material("Cytosine", 1.0, 1.0, 0.2)

# --- BIO_2: DNA ---
def build_dna(name, pairs=10, unzipped_at=10, z_spacing=0.2, angle_step=36):
    cleanup()
    radius = 0.5
    for i in range(pairs):
        z = i * z_spacing - (pairs*z_spacing)/2
        angle = math.radians(i * angle_step)
        
        # If unzipped, stop rotating and separate
        if i >= unzipped_at:
            angle = math.radians(unzipped_at * angle_step)
            spread = (i - unzipped_at) * 0.1
            x1 = math.cos(angle) * (radius + spread)
            y1 = math.sin(angle) * (radius + spread)
            x2 = math.cos(angle + math.pi) * (radius + spread)
            y2 = math.sin(angle + math.pi) * (radius + spread)
        else:
            x1 = math.cos(angle) * radius
            y1 = math.sin(angle) * radius
            x2 = math.cos(angle + math.pi) * radius
            y2 = math.sin(angle + math.pi) * radius
            
        make_sphere(f"BB_{i}_L", 0.1, (x1, y1, z), mat_backbone)
        make_sphere(f"BB_{i}_R", 0.1, (x2, y2, z), mat_backbone)
        
        # Add base pairs if zipped, or split if unzipped
        base_mat1 = mat_adenine if i % 2 == 0 else mat_guanine
        base_mat2 = mat_thymine if i % 2 == 0 else mat_cytosine
        
        if i < unzipped_at:
            # draw cylinder between them
            mid = ((x1+x2)/2, (y1+y2)/2, z)
            dist = math.sqrt((x1-x2)**2 + (y1-y2)**2)
            cyl = make_cylinder(f"Pair_{i}", 0.05, dist, mid, material=base_mat1)
            cyl.rotation_euler = mathutils.Vector((x2-x1, y2-y1, 0)).to_track_quat('Z','Y').to_euler()
        else:
            # draw half cylinders on each side
            dx1 = -math.cos(angle)*0.15; dy1 = -math.sin(angle)*0.15
            dx2 = math.cos(angle)*0.15; dy2 = math.sin(angle)*0.15
            c1 = make_cylinder(f"H1_{i}", 0.05, 0.3, (x1+dx1, y1+dy1, z), material=base_mat1)
            c1.rotation_euler = mathutils.Vector((x2-x1, y2-y1, 0)).to_track_quat('Z','Y').to_euler()
            c2 = make_cylinder(f"H2_{i}", 0.05, 0.3, (x2+dx2, y2+dy2, z), material=base_mat2)
            c2.rotation_euler = mathutils.Vector((x2-x1, y2-y1, 0)).to_track_quat('Z','Y').to_euler()
            
    bpy.ops.object.select_all(action='SELECT')
    export_glb(name)

build_dna("bio02_dna_helix.glb", pairs=12, unzipped_at=12)
build_dna("bio02_dna_unzipped.glb", pairs=12, unzipped_at=6)

# --- BIO_3: Mitosis / Meiosis ---
mat_cell = create_material("Cell", 0.8, 0.8, 0.9, 0.3, True)
mat_chrom = create_material("Chromosome", 0.9, 0.2, 0.8)
mat_spindle = create_material("Spindle", 0.8, 0.9, 0.4, 0.5, True)

def build_mitosis(name, phase):
    cleanup()
    if phase == 'prophase':
        make_sphere("Cell", 1.0, (0,0,0), mat_cell)
        make_cylinder("Chrom1", 0.1, 0.6, (0.2, 0.2, 0), rot=(0.2,0.5,0), material=mat_chrom)
        make_cylinder("Chrom2", 0.1, 0.6, (-0.2, -0.1, 0.2), rot=(-0.3,0.1,0.5), material=mat_chrom)
        make_cylinder("Chrom3", 0.1, 0.6, (0, 0, -0.3), rot=(0,0.8,0), material=mat_chrom)
    elif phase == 'metaphase':
        make_sphere("Cell", 1.0, (0,0,0), mat_cell)
        make_cylinder("Chrom1", 0.1, 0.6, (0, 0.4, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
        make_cylinder("Chrom2", 0.1, 0.6, (0, 0, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
        make_cylinder("Chrom3", 0.1, 0.6, (0, -0.4, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
        # Spindles
        make_cylinder("SpindleA1", 0.02, 1.0, (0.4, 0.2, 0), rot=(0,math.radians(90),math.radians(20)), material=mat_spindle)
        make_cylinder("SpindleA2", 0.02, 1.0, (-0.4, 0.2, 0), rot=(0,math.radians(90),math.radians(-20)), material=mat_spindle)
    elif phase == 'anaphase':
        make_sphere("Cell", 1.0, (0,0,0), mat_cell)
        make_sphere("Cell_Stretch", 1.0, (0,0,0), mat_cell)
        bpy.data.objects["Cell_Stretch"].scale = (1.5, 0.8, 0.8)
        make_cylinder("ChromL1", 0.1, 0.3, (-0.4, 0.4, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
        make_cylinder("ChromR1", 0.1, 0.3, (0.4, 0.4, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
        make_cylinder("ChromL2", 0.1, 0.3, (-0.4, 0, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
        make_cylinder("ChromR2", 0.1, 0.3, (0.4, 0, 0), rot=(0,0,math.radians(90)), material=mat_chrom)
    
    bpy.ops.object.select_all(action='SELECT')
    export_glb(name)

build_mitosis("bio03_prophase.glb", 'prophase')
build_mitosis("bio03_metaphase.glb", 'metaphase')
build_mitosis("bio03_anaphase.glb", 'anaphase')

# --- BIO_4: Heart ---
mat_muscle = create_material("Muscle", 0.8, 0.3, 0.3)
mat_vein = create_material("Vein", 0.3, 0.3, 0.8)

cleanup()
make_sphere("RV", 0.4, (-0.4, -0.4, 0), mat_vein)
make_sphere("LV", 0.5, (0.4, -0.4, 0), mat_muscle)
make_sphere("RA", 0.3, (-0.4, 0.4, 0), mat_vein)
make_sphere("LA", 0.3, (0.4, 0.4, 0), mat_muscle)
# Aorta & Vena Cava
make_cylinder("Aorta", 0.15, 0.8, (0.2, 0.8, 0), rot=(0.2, 0, 0.2), material=mat_muscle)
make_cylinder("VenaCava", 0.15, 0.8, (-0.4, 0.8, -0.1), rot=(0,0,0), material=mat_vein)
bpy.ops.object.select_all(action='SELECT')
export_glb("bio04_heart.glb")

# --- BIO_5: Neuron ---
mat_soma = create_material("Soma", 0.9, 0.8, 0.3)
mat_myelin = create_material("Myelin", 0.8, 0.8, 0.8)
mat_signal = create_emission_material("Signal", 1.0, 1.0, 0.1, 5.0)

cleanup()
# Body
make_sphere("Soma", 0.4, (0,0,0), mat_soma)
# Dendrites
make_cylinder("D1", 0.05, 0.6, (-0.4, 0.4, 0), rot=(math.radians(45),0,math.radians(45)), material=mat_soma)
make_cylinder("D2", 0.05, 0.6, (0.4, 0.3, 0), rot=(math.radians(-30),0,math.radians(-45)), material=mat_soma)
# Axon
make_cylinder("Axon", 0.08, 2.0, (0, -1.0, 0), rot=(math.radians(90),0,0), material=mat_soma)
# Myelin Sheaths
for i in range(3):
    m = make_cylinder(f"Myelin_{i}", 0.12, 0.4, (0, -0.6 - i*0.6, 0), rot=(math.radians(90),0,0), material=mat_myelin)
    # Add a signal node (action potential pulse visualization location)
    make_sphere(f"Node_{i}", 0.15, (0, -0.9 - i*0.6, 0), mat_signal)

bpy.ops.object.select_all(action='SELECT')
export_glb("bio05_neuron.glb")

print("All Biology GLBs generated successfully!")
