import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  api, errorMessage,
  type Equipment, type ServiceType, type Urgency,
} from '../api'
import { URGENCY_LABEL } from '../format'
import { ZONES } from '../zones'

const STEPS = ['Service', 'Equipment', 'Location', 'Details', 'Review']

interface Form {
  serviceTypeId: number | null
  equipmentId: number | null
  zoneId: string
  addressLine: string
  city: string
  urgency: Urgency
  preferredFrom: string
  preferredTo: string
  description: string
}

const INITIAL: Form = {
  serviceTypeId: null,
  equipmentId: null,
  zoneId: ZONES[0].id,
  addressLine: '',
  city: 'Šiauliai',
  urgency: 'NORMAL',
  preferredFrom: '',
  preferredTo: '',
  description: '',
}

const toIso = (local: string) => (local ? new Date(local).toISOString() : null)

/** Customer: five-step wizard that creates a request (requirement NFR-03: at most five steps). */
export function NewRequestPage() {
  const navigate = useNavigate()
  const [step, setStep] = useState(0)
  const [form, setForm] = useState<Form>(INITIAL)
  const [serviceTypes, setServiceTypes] = useState<ServiceType[]>([])
  const [equipment, setEquipment] = useState<Equipment[]>([])
  const [newEquipment, setNewEquipment] = useState({ name: '', equipmentType: '', model: '', serialNumber: '' })
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    Promise.all([api.listActiveServiceTypes(), api.listMyEquipment()])
      .then(([s, e]) => { setServiceTypes(s); setEquipment(e) })
      .catch((e) => setError(errorMessage(e)))
  }, [])

  const set = <K extends keyof Form>(key: K, value: Form[K]) => setForm((f) => ({ ...f, [key]: value }))
  const service = serviceTypes.find((s) => s.id === form.serviceTypeId)
  const chosenEquipment = equipment.find((e) => e.id === form.equipmentId)
  const zone = ZONES.find((z) => z.id === form.zoneId) ?? ZONES[0]

  /** Returns a message when the current step is not filled in correctly. */
  function problem(): string | null {
    if (step === 0 && form.serviceTypeId === null) return 'Choose a service.'
    if (step === 2 && form.addressLine.trim() === '') return 'Enter the street address.'
    if (step === 3 && form.preferredFrom && form.preferredTo && form.preferredTo <= form.preferredFrom) {
      return 'The preferred time window must end after it starts.'
    }
    return null
  }

  function next() {
    const p = problem()
    if (p) { setError(p); return }
    setError(null)
    setStep(step + 1)
  }

  async function addEquipment() {
    if (newEquipment.name.trim() === '') { setError('Give the equipment a name.'); return }
    setError(null)
    try {
      const created = await api.addEquipment({ ...newEquipment, locationNote: '' })
      setEquipment([...equipment, created])
      set('equipmentId', created.id)
      setNewEquipment({ name: '', equipmentType: '', model: '', serialNumber: '' })
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  async function submit() {
    if (form.serviceTypeId === null) return
    setBusy(true)
    setError(null)
    try {
      const created = await api.createRequest({
        serviceTypeId: form.serviceTypeId,
        equipmentId: form.equipmentId,
        description: form.description,
        addressLine: form.addressLine,
        city: form.city,
        latitude: zone.latitude,
        longitude: zone.longitude,
        preferredFrom: toIso(form.preferredFrom),
        preferredTo: toIso(form.preferredTo),
        urgency: form.urgency,
      })
      navigate(`/requests/${created.id}`)
    } catch (e) {
      setError(errorMessage(e))
      setBusy(false)
    }
  }

  return (
    <section className="card narrow wide">
      <h1>New service request</h1>
      <ol className="steps" aria-label="Progress">
        {STEPS.map((s, i) => (
          <li key={s} className={i === step ? 'current' : i < step ? 'done' : ''} aria-current={i === step ? 'step' : undefined}>
            {i + 1}. {s}
          </li>
        ))}
      </ol>

      {step === 0 && (
        <div className="radio-cards" role="radiogroup" aria-label="Service">
          {serviceTypes.map((s) => (
            <label key={s.id} className={`radio-card${form.serviceTypeId === s.id ? ' selected' : ''}`}>
              <input type="radio" name="service" checked={form.serviceTypeId === s.id} onChange={() => set('serviceTypeId', s.id)} />
              <span>
                <strong>{s.name}</strong>
                <span className="hint">{s.description ?? ''} Takes about {s.defaultDurationMin} min.</span>
              </span>
            </label>
          ))}
        </div>
      )}

      {step === 1 && (
        <div className="stack">
          <label>
            Which equipment is it? (optional)
            <select value={form.equipmentId ?? ''} onChange={(e) => set('equipmentId', e.target.value ? Number(e.target.value) : null)}>
              <option value="">Not specified</option>
              {equipment.map((e) => (
                <option key={e.id} value={e.id}>{e.name}{e.model ? ` (${e.model})` : ''}</option>
              ))}
            </select>
          </label>
          <fieldset>
            <legend>Or add new equipment</legend>
            <div className="stack">
              <label>
                Name
                <input value={newEquipment.name} onChange={(e) => setNewEquipment({ ...newEquipment, name: e.target.value })} />
              </label>
              <div className="grid2">
                <label>
                  Type
                  <input value={newEquipment.equipmentType} onChange={(e) => setNewEquipment({ ...newEquipment, equipmentType: e.target.value })} />
                </label>
                <label>
                  Model
                  <input value={newEquipment.model} onChange={(e) => setNewEquipment({ ...newEquipment, model: e.target.value })} />
                </label>
              </div>
              <label>
                Serial number
                <input value={newEquipment.serialNumber} onChange={(e) => setNewEquipment({ ...newEquipment, serialNumber: e.target.value })} />
              </label>
              <button type="button" onClick={() => void addEquipment()}>Add equipment</button>
            </div>
          </fieldset>
        </div>
      )}

      {step === 2 && (
        <div className="stack">
          <label>
            Area of the city
            <select value={form.zoneId} onChange={(e) => set('zoneId', e.target.value)}>
              {ZONES.map((z) => <option key={z.id} value={z.id}>{z.name}</option>)}
            </select>
            <span className="hint">The prototype plans routes by area; exact geocoding is outside its scope.</span>
          </label>
          <label>
            Street address
            <input value={form.addressLine} onChange={(e) => set('addressLine', e.target.value)} autoComplete="street-address" />
          </label>
          <label>
            City
            <input value={form.city} onChange={(e) => set('city', e.target.value)} autoComplete="address-level2" />
          </label>
        </div>
      )}

      {step === 3 && (
        <div className="stack">
          <fieldset>
            <legend>How urgent is it?</legend>
            <div className="checks">
              {(Object.keys(URGENCY_LABEL) as Urgency[]).map((u) => (
                <label key={u} className="check">
                  <input type="radio" name="urgency" checked={form.urgency === u} onChange={() => set('urgency', u)} />
                  {URGENCY_LABEL[u]}
                </label>
              ))}
            </div>
            <p className="hint">Urgent and emergency requests are planned first and must be answered sooner.</p>
          </fieldset>
          <div className="grid2">
            <label>
              Preferred from (optional)
              <input type="datetime-local" value={form.preferredFrom} onChange={(e) => set('preferredFrom', e.target.value)} />
            </label>
            <label>
              Preferred until (optional)
              <input type="datetime-local" value={form.preferredTo} onChange={(e) => set('preferredTo', e.target.value)} />
            </label>
          </div>
          <label>
            What is wrong? (optional)
            <textarea rows={4} maxLength={2000} value={form.description} onChange={(e) => set('description', e.target.value)} />
          </label>
        </div>
      )}

      {step === 4 && (
        <dl className="facts">
          <dt>Service</dt><dd>{service?.name}</dd>
          <dt>Equipment</dt><dd>{chosenEquipment ? chosenEquipment.name : 'Not specified'}</dd>
          <dt>Address</dt><dd>{form.addressLine}, {form.city} ({zone.name})</dd>
          <dt>Urgency</dt><dd>{URGENCY_LABEL[form.urgency]}</dd>
          {form.preferredFrom && (<><dt>Preferred from</dt><dd>{new Date(form.preferredFrom).toLocaleString()}</dd></>)}
          {form.preferredTo && (<><dt>Preferred until</dt><dd>{new Date(form.preferredTo).toLocaleString()}</dd></>)}
          {form.description && (<><dt>Description</dt><dd>{form.description}</dd></>)}
        </dl>
      )}

      {error && <p className="error" role="alert">{error}</p>}

      <div className="actions spread">
        <button type="button" className="secondary" disabled={step === 0} onClick={() => { setError(null); setStep(step - 1) }}>Back</button>
        {step < STEPS.length - 1
          ? <button type="button" onClick={next}>Next</button>
          : <button type="button" disabled={busy} onClick={() => void submit()}>{busy ? 'Sending…' : 'Send request'}</button>}
      </div>
    </section>
  )
}
