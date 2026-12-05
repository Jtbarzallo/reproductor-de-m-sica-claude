using System;

namespace RitmoJat
{
    /// Una nota ya convertida a segundos. Sin dependencias de Unity.
    [Serializable]
    public struct NoteData
    {
        public float time;      // segundos desde el inicio de la canción (incluye el offset)
        public int lane;        // 0..4 (verde, rojo, amarillo, azul, naranja)
        public float duration;  // 0 = nota normal; > 0 = sostenida, en segundos
    }

    /// Mapa de una canción: notas ordenadas por tiempo.
    [Serializable]
    public class ChartData
    {
        public string title = "";
        public string audioFile = "";
        public float bpm;
        public float audioOffset;
        public NoteData[] notes = Array.Empty<NoteData>();

        public void SortNotes()
        {
            Array.Sort(notes, (a, b) => a.time.CompareTo(b.time));
        }

        public float LastNoteEnd
        {
            get
            {
                float end = 0f;
                foreach (NoteData n in notes)
                    end = Math.Max(end, n.time + n.duration);
                return end;
            }
        }
    }
}
