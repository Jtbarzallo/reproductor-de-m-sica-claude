using UnityEngine;

namespace RitmoJat
{
    /// Formato JSON propio del juego (alternativo al .chart). Útil para mapas hechos a mano.
    public static class ChartJson
    {
        public static ChartData FromJson(string json)
        {
            ChartData chart = JsonUtility.FromJson<ChartData>(json);
            if (chart.notes == null) chart.notes = new NoteData[0];
            chart.SortNotes();
            return chart;
        }

        public static string ToJson(ChartData chart)
        {
            return JsonUtility.ToJson(chart, true);
        }
    }
}
