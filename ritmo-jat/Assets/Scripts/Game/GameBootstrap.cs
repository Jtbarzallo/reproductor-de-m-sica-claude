using UnityEngine;

namespace RitmoJat
{
    /// Une las piezas: carga el chart, arranca el reloj y decide cuándo termina la canción.
    /// El AudioSource de SongClock debe tener el clip de la canción asignado en el Inspector.
    public class GameBootstrap : MonoBehaviour
    {
        [SerializeField] private SongClock clock;
        [SerializeField] private LaneController lanes;
        [SerializeField] private ScoreSystem score;
        [Tooltip("Archivo .chart guardado como .txt para que Unity lo importe (Assets/Charts/demo.chart.txt).")]
        [SerializeField] private TextAsset chartFile;
        [Tooltip("Segundos extra después de la última nota antes de cerrar la canción.")]
        [SerializeField] private float endPadding = 2f;

        private ChartData chart;
        private bool finished;

        private void Start()
        {
            chart = ChartParser.Parse(chartFile.text);
            score.Reset();
            lanes.Load(chart);
            clock.Play();
            Debug.Log("Canción: " + chart.title + " · " + chart.notes.Length + " notas · " + chart.bpm + " BPM");
        }

        private void Update()
        {
            if (finished || !clock.IsPlaying) return;
            if (clock.SongTime > chart.LastNoteEnd + endPadding) Finish();
        }

        private void Finish()
        {
            finished = true;
            clock.Stop();
            Debug.Log("Resultado — Puntaje: " + score.Score +
                      " · Perfect: " + score.Perfects +
                      " · Good: " + score.Goods +
                      " · Fallos: " + score.Misses +
                      " · Combo máximo: " + score.MaxCombo);
        }

        private void OnDestroy()
        {
            GameEvents.NoteJudged = null;
        }
    }
}
