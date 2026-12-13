# Wx3D — plan

App 3D modeling ala Blender untuk Android.

## Stack
- Kotlin + Jetpack Compose (UI)
- Filament (render PBR) — ditambah di Fase 2, saat mulai dipakai
- Mesh editing: half-edge buatan sendiri
- Build APK: GitHub Actions

## Struktur
```
app/src/main/kotlin/wx3d/
  ui/      viewport, outliner, properties, toolbar
  core/    scene, mesh (half-edge), selection, undo
  ops/     extrude, inset, bevel, loopcut, subdivide
  render/  Filament, grid, gizmo
  io/      project (.wx3d), obj, glTF, stl
```

## Fase
1. Setup: project Android, Compose, build APK otomatis
2. Object mode: viewport sentuh, primitif, select, gizmo move/rotate/scale, snapping, undo/redo, save/load, export OBJ/glTF
3. Edit mode: select vertex/edge/face, extrude, inset, bevel, loop cut, merge/delete, proportional editing
4. Material & light: PBR, tekstur, HDRI, lampu
5. Modifier: subdivision, mirror, array, boolean
6. Sculpt: brush draw, smooth, grab
7. Animasi: keyframe, timeline, armature + skinning
8. Render & export: render gambar, import/export OBJ, glTF, STL

## Tidak masuk
Path tracing, simulasi (cloth/fluid/partikel), geometry nodes, compositor, video editor, scripting Python.
