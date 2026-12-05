using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;

namespace RitmoJat
{
    /// Lee archivos .chart de Clone Hero / Moonscraper y los convierte a ChartData (segundos).
    /// Sin dependencias de Unity: se prueba directamente.
    public static class ChartParser
    {
        private const int DefaultResolution = 192;
        private const double DefaultBpm = 120.0;
        private const int MaxFret = 4;                       // 0..4 = fretes; 5+ (forzadas, tap, open) se ignoran
        private static readonly string[] TrackPriority = { "ExpertSingle", "HardSingle", "MediumSingle", "EasySingle" };

        private struct Tempo
        {
            public long tick;
            public double bpm;
        }

        public static ChartData Parse(string text)
        {
            if (text == null) throw new ArgumentNullException("text");
            text = text.TrimStart('﻿');
            Dictionary<string, List<KeyValuePair<string, string>>> sections = ReadSections(text);

            string title = "";
            int resolution = DefaultResolution;
            float offset = 0f;

            List<KeyValuePair<string, string>> song;
            if (sections.TryGetValue("Song", out song))
            {
                foreach (KeyValuePair<string, string> kv in song)
                {
                    if (kv.Key == "Name") title = Unquote(kv.Value);
                    else if (kv.Key == "Resolution") resolution = int.Parse(kv.Value, CultureInfo.InvariantCulture);
                    else if (kv.Key == "Offset") offset = float.Parse(kv.Value, CultureInfo.InvariantCulture);
                }
            }
            if (resolution <= 0) throw new InvalidDataException("Resolution debe ser mayor que 0.");

            List<Tempo> tempos = ReadTempos(sections);
            List<KeyValuePair<string, string>> track = PickTrack(sections);

            var notes = new List<NoteData>();
            foreach (KeyValuePair<string, string> kv in track)
            {
                string[] parts = kv.Value.Split(' ');
                if (parts.Length < 3 || parts[0] != "N") continue;

                int lane = int.Parse(parts[1], CultureInfo.InvariantCulture);
                if (lane < 0 || lane > MaxFret) continue;

                long tick = long.Parse(kv.Key, CultureInfo.InvariantCulture);
                long length = long.Parse(parts[2], CultureInfo.InvariantCulture);

                double start = TickToSeconds(tick, tempos, resolution);
                double dur = length > 0 ? TickToSeconds(tick + length, tempos, resolution) - start : 0.0;

                notes.Add(new NoteData
                {
                    time = (float)(start + offset),
                    lane = lane,
                    duration = (float)dur
                });
            }

            var chart = new ChartData
            {
                title = title,
                audioFile = "",
                bpm = (float)tempos[0].bpm,
                audioOffset = offset,
                notes = notes.ToArray()
            };
            chart.SortNotes();
            return chart;
        }

        // ---- Lectura del texto -------------------------------------------------

        private static Dictionary<string, List<KeyValuePair<string, string>>> ReadSections(string text)
        {
            var sections = new Dictionary<string, List<KeyValuePair<string, string>>>(StringComparer.Ordinal);
            List<KeyValuePair<string, string>> current = null;

            foreach (string raw in text.Split('\n'))
            {
                string line = raw.Trim();
                if (line.Length == 0 || line == "{" || line == "}") continue;

                if (line[0] == '[' && line[line.Length - 1] == ']')
                {
                    current = new List<KeyValuePair<string, string>>();
                    sections[line.Substring(1, line.Length - 2)] = current;
                    continue;
                }

                if (current == null) continue;
                int eq = line.IndexOf('=');
                if (eq < 0) continue;
                current.Add(new KeyValuePair<string, string>(
                    line.Substring(0, eq).Trim(),
                    line.Substring(eq + 1).Trim()));
            }
            return sections;
        }

        private static List<Tempo> ReadTempos(Dictionary<string, List<KeyValuePair<string, string>>> sections)
        {
            var tempos = new List<Tempo>();
            List<KeyValuePair<string, string>> sync;
            if (sections.TryGetValue("SyncTrack", out sync))
            {
                foreach (KeyValuePair<string, string> kv in sync)
                {
                    string[] parts = kv.Value.Split(' ');
                    if (parts.Length != 2 || parts[0] != "B") continue;
                    // En .chart el BPM se guarda multiplicado por 1000 (120000 = 120 BPM).
                    tempos.Add(new Tempo
                    {
                        tick = long.Parse(kv.Key, CultureInfo.InvariantCulture),
                        bpm = long.Parse(parts[1], CultureInfo.InvariantCulture) / 1000.0
                    });
                }
            }

            tempos.Sort((a, b) => a.tick.CompareTo(b.tick));
            if (tempos.Count == 0 || tempos[0].tick > 0)
            {
                tempos.Insert(0, new Tempo { tick = 0, bpm = DefaultBpm });
            }
            return tempos;
        }

        private static List<KeyValuePair<string, string>> PickTrack(Dictionary<string, List<KeyValuePair<string, string>>> sections)
        {
            foreach (string name in TrackPriority)
            {
                List<KeyValuePair<string, string>> t;
                if (sections.TryGetValue(name, out t)) return t;
            }
            foreach (KeyValuePair<string, List<KeyValuePair<string, string>>> s in sections)
            {
                if (s.Key.EndsWith("Single", StringComparison.Ordinal)) return s.Value;
            }
            throw new InvalidDataException("El .chart no tiene una pista de guitarra (por ejemplo [ExpertSingle]).");
        }

        // ---- Conversión de ticks a segundos -----------------------------------

        /// Recorre los cambios de tempo. Cada tramo usa su propio BPM.
        private static double TickToSeconds(long tick, List<Tempo> tempos, int resolution)
        {
            double seconds = 0.0;
            for (int i = 0; i < tempos.Count; i++)
            {
                long start = tempos[i].tick;
                if (tick <= start) break;

                long end = i + 1 < tempos.Count ? tempos[i + 1].tick : long.MaxValue;
                long until = Math.Min(tick, end);
                seconds += (until - start) * 60.0 / (tempos[i].bpm * resolution);

                if (tick <= end) break;
            }
            return seconds;
        }

        private static string Unquote(string value)
        {
            if (value.Length >= 2 && value[0] == '"' && value[value.Length - 1] == '"')
                return value.Substring(1, value.Length - 2);
            return value;
        }
    }
}
