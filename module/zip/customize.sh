D=/data/adb/remoteku; mkdir -p $D
SRC=/sdcard/remoteku_pin.txt
if [ -f $SRC ]; then
  PIN=$(tr -cd '0-9' < $SRC)
  [ ${#PIN} -ge 6 ] || abort "PIN minimal 6 angka"
  echo "$PIN" > $D/pin; rm $SRC
fi
[ -f $D/pin ] || abort "Buat dulu /sdcard/remoteku_pin.txt berisi PIN"
chmod 600 $D/pin
if [ "$ARCH" = arm64 ]; then mv $MODPATH/vinput-arm64 $MODPATH/vinput; else mv $MODPATH/vinput-arm $MODPATH/vinput; fi
rm -f $MODPATH/vinput-arm*
set_perm $MODPATH/vinput 0 0 0755
