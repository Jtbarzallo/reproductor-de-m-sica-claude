using UnityEngine;

namespace RitmoJat
{
    /// Representación visual de una nota. El pivote de la cola está en la base.
    public class NoteView : MonoBehaviour
    {
        [Tooltip("Hijo con la cola de la sostenida. Se oculta en notas normales.")]
        [SerializeField] private Transform tail;

        public NoteData Data { get; private set; }

        public void Setup(NoteData data, float unitsPerSecond)
        {
            Data = data;
            if (tail == null) return;

            float length = data.duration * unitsPerSecond;
            tail.gameObject.SetActive(length > 0f);
            tail.localScale = new Vector3(1f, length, 1f);
        }
    }
}
