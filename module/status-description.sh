#!/system/bin/sh
# Plain UTF-8 for manager display. Keep properties other than description intact.
miapp_description() {
  description="[$1] 额外增加系统分身数量,使系统最多支持9个分身(系统自带一个+模块提供八个位置:998/997/996/995/994/993/992/991) 适配澎湃OS 1.0/2.0/3.0/4.0(SDK34/35/36/37) 本地定制9分身版(非上游正式版) Github:isxlan0/MiAppRepeatedlyPass"
  { while IFS= read -r line || [ -n "$line" ]; do
      case "$line" in description=*) printf 'description=%s\n' "$description";; *) printf '%s\n' "$line";; esac
    done < "$MODDIR/module.prop"
  } > "$MODDIR/module.prop.health.tmp" && chmod 0644 "$MODDIR/module.prop.health.tmp" && mv -f "$MODDIR/module.prop.health.tmp" "$MODDIR/module.prop"
}
miapp_native_status() {
  { printf 'boot=%s\n' "$(cat /proc/sys/kernel/random/boot_id)"; printf 'state=%s\ndetail=%s\n' "$1" "$2";
  } > "$MODDIR/native-boot.status.tmp" && mv -f "$MODDIR/native-boot.status.tmp" "$MODDIR/native-boot.status"
}
