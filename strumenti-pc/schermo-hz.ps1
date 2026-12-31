# Legge o cambia la frequenza (Hz) del monitor principale, senza toccare la risoluzione.
#   schermo-hz.ps1            mostra la frequenza attuale e quelle disponibili
#   schermo-hz.ps1 -Hz 165    imposta 165 Hz
# Il cambio non viene salvato in Windows: un riavvio riporta sempre alla frequenza normale.
param([int]$Hz = 0)

if (-not ('F12.Display' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;

namespace F12 {
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    public struct DevMode {
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string DeviceName;
        public short SpecVersion, DriverVersion, Size, DriverExtra;
        public int Fields, PositionX, PositionY, Orientation, FixedOutput;
        public short Color, Duplex, YResolution, TTOption, Collate;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string FormName;
        public short LogPixels;
        public int BitsPerPel, Width, Height, DisplayFlags, Frequency;
        public int ICMMethod, ICMIntent, MediaType, DitherType, Reserved1, Reserved2, PanningWidth, PanningHeight;
    }

    public static class Display {
        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        static extern bool EnumDisplaySettingsW(string device, int mode, ref DevMode dm);
        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        static extern int ChangeDisplaySettingsExW(string device, ref DevMode dm, IntPtr hwnd, int flags, IntPtr param);

        static DevMode NewMode() {
            DevMode dm = new DevMode();
            dm.Size = (short)Marshal.SizeOf(typeof(DevMode));
            return dm;
        }

        public static DevMode Current() {
            DevMode dm = NewMode();
            EnumDisplaySettingsW(null, -1, ref dm);
            return dm;
        }

        public static int[] Available() {
            DevMode now = Current();
            SortedSet<int> found = new SortedSet<int>();
            DevMode dm = NewMode();
            for (int i = 0; EnumDisplaySettingsW(null, i, ref dm); i++) {
                if (dm.Width == now.Width && dm.Height == now.Height) found.Add(dm.Frequency);
            }
            int[] result = new int[found.Count];
            found.CopyTo(result);
            return result;
        }

        // 0 = riuscito. Prima prova il modo (flag 2), poi lo applica.
        public static int SetFrequency(int hz) {
            DevMode dm = Current();
            if (dm.Frequency == hz) return 0;
            dm.Frequency = hz;
            dm.Fields = 0x80000 | 0x100000 | 0x400000;
            int test = ChangeDisplaySettingsExW(null, ref dm, IntPtr.Zero, 2, IntPtr.Zero);
            if (test != 0) return test;
            return ChangeDisplaySettingsExW(null, ref dm, IntPtr.Zero, 0, IntPtr.Zero);
        }
    }
}
'@
}

function Set-ScreenHz([int]$target) {
    # Alcuni monitor dichiarano 74 o 164 invece di 75 o 165
    $match = [F12.Display]::Available() | Where-Object { [math]::Abs($_ - $target) -le 1 } |
        Sort-Object { [math]::Abs($_ - $target) } | Select-Object -First 1
    if (-not $match) { return $false }
    return ([F12.Display]::SetFrequency($match) -eq 0)
}

# Eseguito da solo (non caricato da un altro script)
if ($MyInvocation.InvocationName -ne '.') {
    if ($Hz -gt 0) { "Impostato ${Hz} Hz: $(Set-ScreenHz $Hz)" }
    $now = [F12.Display]::Current()
    "Attuale: $($now.Width)x$($now.Height) a $($now.Frequency) Hz"
    "Disponibili: $([F12.Display]::Available() -join ', ')"
}
