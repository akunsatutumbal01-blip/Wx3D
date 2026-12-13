# Wx3D — plan

App 3D modeling ala Blender untuk Android.

## Stack
- Kotlin + Jetpack Compose (UI)
- Render: OpenGL ES 2 (platform) untuk Fase 2-3; Filament (PBR) masuk di Fase 4 saat dibutuhkan
- Mesh editing: half-edge buatan sendiri
- Build APK: GitHub Actions

## Struktur
```
app/src/main/kotlin/wx3d/
  ui/      viewport, outliner, properties, toolbar
  core/    scene, mesh (half-edge), selection, undo
  ops/     extrude, inset, bevel, loopcut, subdivide
  render/  viewport GL, grid, gizmo
  io/      project (.wx3d), obj, glTF, stl
```

## Fase
1. Setup: project Android, Compose, build APK otomatis — **selesai**
2. Object mode — **sebagian**: viewport sentuh (orbit/pan/zoom), grid lantai + sumbu X/Z, 4 primitif, tap-select, mode Move/Rotate/Scale (drag 1 jari, tanpa gizmo sumbu), undo/redo, delete, simpan/muat otomatis (`scene.wx3d`, saat app ke background) sudah ada. Sisa: gizmo sumbu, snapping, export OBJ/glTF
3. Edit mode: select vertex/edge/face, extrude, inset, bevel, loop cut, merge/delete, proportional editing
4. Material & light: PBR, tekstur, HDRI, lampu
5. Modifier: subdivision, mirror, array, boolean
6. Sculpt: brush draw, smooth, grab
7. Animasi: keyframe, timeline, armature + skinning
8. Render & export: render gambar, import/export OBJ, glTF, STL

## Tidak masuk
Path tracing, simulasi (cloth/fluid/partikel), geometry nodes, compositor, video editor, scripting Python.
