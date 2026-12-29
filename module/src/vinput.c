// baca "perangkat tipe kode nilai" dari stdin; 0=keyboard 1=mouse 2=gamepad
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <sys/ioctl.h>
#include <linux/uinput.h>

static int make(int kind) {
    int f = open("/dev/uinput", O_WRONLY), i;
    if (f < 0) { perror("buka /dev/uinput"); return -1; }
    struct uinput_user_dev d;
    memset(&d, 0, sizeof d);
    snprintf(d.name, sizeof d.name, "RemoteKu %s", kind == 0 ? "Keyboard" : kind == 1 ? "Mouse" : "Gamepad");
    d.id.bustype = BUS_USB; d.id.vendor = 0x1209; d.id.product = 0x5200 + kind;
    ioctl(f, UI_SET_EVBIT, EV_KEY);
    if (kind == 0) for (i = 1; i < 600; i++) { if (i < 0x100 || i >= 0x160) ioctl(f, UI_SET_KEYBIT, i); }
    if (kind == 1) {
        for (i = BTN_LEFT; i <= BTN_MIDDLE; i++) ioctl(f, UI_SET_KEYBIT, i);
        ioctl(f, UI_SET_EVBIT, EV_REL);
        ioctl(f, UI_SET_RELBIT, REL_X); ioctl(f, UI_SET_RELBIT, REL_Y); ioctl(f, UI_SET_RELBIT, REL_WHEEL);
    }
    if (kind == 2) {
        for (i = BTN_SOUTH; i <= BTN_THUMBR; i++) ioctl(f, UI_SET_KEYBIT, i);
        ioctl(f, UI_SET_EVBIT, EV_ABS);
        int axis[] = {ABS_X, ABS_Y, ABS_Z, ABS_RZ};
        for (i = 0; i < 4; i++) { ioctl(f, UI_SET_ABSBIT, axis[i]); d.absmin[axis[i]] = -100; d.absmax[axis[i]] = 100; }
        for (i = ABS_HAT0X; i <= ABS_HAT0Y; i++) { ioctl(f, UI_SET_ABSBIT, i); d.absmin[i] = -1; d.absmax[i] = 1; }
    }
    if (write(f, &d, sizeof d) != sizeof d || ioctl(f, UI_DEV_CREATE)) { perror("buat perangkat"); return -1; }
    return f;
}

int main(void) {
    int f[3], k, t, c, v, i;
    for (i = 0; i < 3; i++) if ((f[i] = make(i)) < 0) return 1;
    while (scanf("%d %d %d %d", &k, &t, &c, &v) == 4) {
        if (k < 0 || k > 2) continue;
        struct input_event e[2];
        memset(e, 0, sizeof e);
        e[0].type = t; e[0].code = c; e[0].value = v;
        e[1].type = EV_SYN;
        if (write(f[k], e, sizeof e) < 0) perror("kirim");
    }
    return 0;
}
