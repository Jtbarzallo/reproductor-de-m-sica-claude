using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Pool;

namespace RitmoJat
{
    /// Carriles: crea las notas, lee las teclas y decide aciertos y fallos por tiempo.
    /// No usa colliders: todo se compara contra el reloj.
    public class LaneController : MonoBehaviour
    {
        [SerializeField] private SongClock clock;
        [SerializeField] private NoteView notePrefab;
        [SerializeField] private Transform[] hitPoints;
        [SerializeField] private KeyCode[] keys = { KeyCode.D, KeyCode.F, KeyCode.J, KeyCode.K, KeyCode.L };
        [Tooltip("Segundos desde que la nota aparece hasta la línea de golpe.")]
        [SerializeField] private float travelTime = 2f;
        [Tooltip("Altura visual del recorrido de la nota.")]
        [SerializeField] private float noteHeight = 8f;

        private ChartData chart;
        private int spawnIndex;
        private Queue<NoteView>[] waiting;     // notas esperando el golpe, por carril
        private NoteView[] holding;            // sostenida en curso, por carril
        private Judgement[] holdJudge;         // juicio del golpe inicial de la sostenida
        private ObjectPool<NoteView> pool;

        private float UnitsPerSecond { get { return noteHeight / travelTime; } }

        private void Awake()
        {
            int lanes = hitPoints.Length;
            waiting = new Queue<NoteView>[lanes];
            for (int i = 0; i < lanes; i++) waiting[i] = new Queue<NoteView>();
            holding = new NoteView[lanes];
            holdJudge = new Judgement[lanes];

            pool = new ObjectPool<NoteView>(
                () => Instantiate(notePrefab),
                v => v.gameObject.SetActive(true),
                v => v.gameObject.SetActive(false),
                v => Destroy(v.gameObject),
                true, 64, 512);
        }

        public void Load(ChartData data)
        {
            chart = data;
            spawnIndex = 0;
        }

        private void Update()
        {
            if (chart == null || !clock.IsPlaying) return;

            double judgeNow = clock.JudgeTime;

            SpawnNotes();
            ReadInput(judgeNow);     // antes que los fallos: un golpe a tiempo siempre gana
            CheckHolds(judgeNow);
            CheckMisses(judgeNow);
            MoveNotes();
        }

        private void SpawnNotes()
        {
            while (spawnIndex < chart.notes.Length &&
                   chart.notes[spawnIndex].time - travelTime <= clock.SongTime)
            {
                NoteData n = chart.notes[spawnIndex++];
                NoteView v = pool.Get();
                v.Setup(n, UnitsPerSecond);
                waiting[n.lane].Enqueue(v);
            }
        }

        private void ReadInput(double judgeNow)
        {
            for (int i = 0; i < keys.Length && i < waiting.Length; i++)
            {
                if (holding[i] != null)
                {
                    if (Input.GetKeyUp(keys[i])) ReleaseHold(i, judgeNow);
                    continue;
                }

                if (!Input.GetKeyDown(keys[i]) || waiting[i].Count == 0) continue;

                NoteView target = waiting[i].Peek();
                double delta = judgeNow - target.Data.time;
                Judgement j;
                if (!Judge.TryClassify(delta, out j)) continue;   // fuera de ventana: no se consume

                waiting[i].Dequeue();
                if (target.Data.duration > 0f)
                {
                    holding[i] = target;     // la sostenida se juzga al soltarla
                    holdJudge[i] = j;
                }
                else
                {
                    Resolve(target, j);
                }
            }
        }

        private void CheckHolds(double judgeNow)
        {
            for (int i = 0; i < holding.Length; i++)
            {
                NoteView h = holding[i];
                if (h == null) continue;
                double end = h.Data.time + h.Data.duration;
                if (judgeNow >= end) FinishHold(i, holdJudge[i]);
            }
        }

        private void ReleaseHold(int lane, double judgeNow)
        {
            NoteView h = holding[lane];
            double end = h.Data.time + h.Data.duration;
            bool aTiempo = System.Math.Abs(judgeNow - end) <= Judge.GoodWindow;
            FinishHold(lane, aTiempo ? holdJudge[lane] : Judgement.Miss);
        }

        private void FinishHold(int lane, Judgement j)
        {
            NoteView h = holding[lane];
            holding[lane] = null;
            Resolve(h, j);
        }

        private void CheckMisses(double judgeNow)
        {
            for (int i = 0; i < waiting.Length; i++)
            {
                while (waiting[i].Count > 0 && judgeNow - waiting[i].Peek().Data.time > Judge.MissWindow)
                {
                    Resolve(waiting[i].Dequeue(), Judgement.Miss);
                }
            }
        }

        private void MoveNotes()
        {
            double songNow = clock.SongTime;
            for (int i = 0; i < waiting.Length; i++)
            {
                foreach (NoteView v in waiting[i])
                {
                    Vector3 p = hitPoints[i].position;
                    p.y += (float)((v.Data.time - songNow) * UnitsPerSecond);
                    v.transform.position = p;
                }

                if (holding[i] != null)
                {
                    holding[i].transform.position = hitPoints[i].position;   // se queda en la línea
                }
            }
        }

        private void Resolve(NoteView view, Judgement j)
        {
            GameEvents.NoteJudged?.Invoke(view.Data, j);
            pool.Release(view);
        }
    }
}
