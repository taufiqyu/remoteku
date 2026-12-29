MODDIR=${0%/*}
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 5; done
sleep 10
CLASSPATH=$MODDIR/remoteku.dex app_process /system/bin Daemon $MODDIR > /data/adb/remoteku/log.txt 2>&1 &
