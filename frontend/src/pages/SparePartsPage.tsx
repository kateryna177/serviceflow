import { useEffect, useState, type FormEvent } from 'react'
import { api, errorMessage, type SparePart } from '../api'
import { useAuth } from '../auth'

/** The stock of spare parts. Technicians see it; the dispatcher and the administrator also manage it. */
export function SparePartsPage() {
  const { user } = useAuth()
  const canManage = user?.role === 'ADMIN' || user?.role === 'DISPATCHER'
  const [items, setItems] = useState<SparePart[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api.listSpareParts().then(setItems).catch((e) => setError(errorMessage(e)))
  }, [])

  function replace(updated: SparePart) {
    setItems((list) => (list ?? []).map((p) => (p.id === updated.id ? updated : p)))
  }

  const lowCount = (items ?? []).filter((p) => p.low).length

  return (
    <>
      <section className="card">
        <h1>Spare parts</h1>
        <p className="muted">
          Parts are written off automatically when a technician completes a work order.
          {lowCount > 0 && <> <span className="low-stock">{lowCount} item(s) are at or below the reorder level.</span></>}
        </p>
        {error && <p className="error" role="alert">{error}</p>}
        {items === null && !error && <p className="muted">Loading…</p>}
        {items !== null && (
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>SKU</th><th>Name</th><th>In stock</th><th>Reorder level</th>{canManage && <th>Manage</th>}</tr>
              </thead>
              <tbody>
                {items.map((p) => (
                  <PartRow key={p.id} part={p} canManage={canManage} onChanged={replace} />
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {canManage && <AddPartForm onCreated={(p) => setItems((list) => [...(list ?? []), p].sort((a, b) => a.sku.localeCompare(b.sku)))} />}
    </>
  )
}

function PartRow({ part, canManage, onChanged }: { part: SparePart; canManage: boolean; onChanged: (p: SparePart) => void }) {
  const [editing, setEditing] = useState(false)
  const [name, setName] = useState(part.name)
  const [minStock, setMinStock] = useState(String(part.minStock))
  const [quantity, setQuantity] = useState('10')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function run(action: () => Promise<SparePart>) {
    setBusy(true)
    setError(null)
    try {
      onChanged(await action())
      setEditing(false)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <tr>
      <td>{part.sku}</td>
      <td>
        {editing ? <input aria-label="Name" value={name} maxLength={120} onChange={(e) => setName(e.target.value)} /> : part.name}
      </td>
      <td className={part.low ? 'low-stock' : undefined}>
        {part.stockQty}{part.low ? ' (low)' : ''}
      </td>
      <td>
        {editing
          ? <input aria-label="Reorder level" type="number" min={0} value={minStock} onChange={(e) => setMinStock(e.target.value)} />
          : part.minStock}
      </td>
      {canManage && (
        <td>
          <div className="actions">
            {editing ? (
              <>
                <button type="button" disabled={busy || name.trim() === ''} onClick={() => run(() => api.updateSparePart(part.id, name, Number(minStock)))}>Save</button>
                <button type="button" className="secondary" onClick={() => { setEditing(false); setName(part.name); setMinStock(String(part.minStock)) }}>Cancel</button>
              </>
            ) : (
              <>
                <input aria-label={`Quantity to add to ${part.sku}`} type="number" min={1} max={100000} value={quantity} onChange={(e) => setQuantity(e.target.value)} style={{ width: '5rem' }} />
                <button type="button" className="secondary" disabled={busy || Number(quantity) < 1} onClick={() => run(() => api.restockSparePart(part.id, Number(quantity)))}>Add stock</button>
                <button type="button" className="secondary" onClick={() => setEditing(true)}>Edit</button>
              </>
            )}
          </div>
          {error && <p className="error" role="alert">{error}</p>}
        </td>
      )}
    </tr>
  )
}

function AddPartForm({ onCreated }: { onCreated: (p: SparePart) => void }) {
  const [sku, setSku] = useState('')
  const [name, setName] = useState('')
  const [stockQty, setStockQty] = useState('0')
  const [minStock, setMinStock] = useState('0')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      onCreated(await api.createSparePart(sku.trim(), name.trim(), Number(stockQty), Number(minStock)))
      setSku('')
      setName('')
      setStockQty('0')
      setMinStock('0')
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="card narrow">
      <h2>Add a part</h2>
      <form onSubmit={onSubmit}>
        <label>SKU<input required maxLength={40} value={sku} onChange={(e) => setSku(e.target.value)} /></label>
        <label>Name<input required maxLength={120} value={name} onChange={(e) => setName(e.target.value)} /></label>
        <label>Initial stock<input type="number" min={0} value={stockQty} onChange={(e) => setStockQty(e.target.value)} /></label>
        <label>Reorder level<input type="number" min={0} value={minStock} onChange={(e) => setMinStock(e.target.value)} /></label>
        {error && <p className="error" role="alert">{error}</p>}
        <button type="submit" disabled={busy}>Add part</button>
      </form>
    </section>
  )
}
