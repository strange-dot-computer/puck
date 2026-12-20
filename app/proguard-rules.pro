# Keep Puck AccessibilityService & TileService entry points
-keep class computer.strange.puck.service.PuckAccessibilityService { *; }
-keep class computer.strange.puck.service.PuckTileService { *; }

# Shizuku instantiates this Binder by class name.
-keep,allowoptimization class computer.strange.puck.privileged.PuckPrivilegedService {
    public <init>();
}
