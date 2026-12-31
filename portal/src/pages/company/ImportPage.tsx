import { useState } from 'react'
import { Link } from 'react-router'
import { Button } from '../../components/Button'
import { countOf } from '../../components/format'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { COMPANY } from '../../session/sections'
import { useImport } from './ImportContext'
import { StoreFileForm } from './StoreFileForm'
import { StoreRowCard } from './StoreRowCard'
import { readStoreFile, type StoreRowProblem } from './storeFile'
import type { ImportRow } from './useStoreImport'

export function ImportPage() {
  const storeImport = useImport()
  const { rows, managers, invited, progress, start, retry, isMissing, place, clear } = storeImport
  const { isRunning: isActing, error, run } = useAction()
  const isRunning = isActing || storeImport.isRunning
  const [problems, setProblems] = useState<StoreRowProblem[]>([])
  const [openRow, setOpenRow] = useState<number | null>(null)
  const having = (...statuses: ImportRow['state']['status'][]) =>
    rows.filter(({ state }) => statuses.includes(state.status))
  const added = having('added').length
  const known = having('known').length
  const withOtherManager = rows.filter(
    ({ state }) => state.status === 'known' && state.hasOtherManager,
  )
  const unplaced = having('unplaced')
  const failed = having('waiting', 'failed')

  function upload(file: File) {
    setProblems([])
    return run(async () => {
      const read = await readStoreFile(file)
      setProblems(read.problems)
      if (read.problems.length === 0) await start(read.stores)
    })
  }

  const card = (row: ImportRow) => (
    <li key={row.row}>
      <StoreRowCard
        row={row}
        managers={managers}
        isOpen={openRow === row.row}
        disabled={isRunning || openRow !== null}
        onOpen={() =>
          void run(async () => {
            if (await isMissing(row)) setOpenRow(row.row)
          })
        }
        onClose={() => setOpenRow(null)}
        onPlace={async (input, manager) => {
          await place(row.row, input, manager)
          setOpenRow(null)
        }}
      />
    </li>
  )

  return (
    <>
      <p>
        <Link to={COMPANY.path}>Înapoi la magazine</Link>
      </p>
      <h1>Mai multe magazine</h1>
      {error && <Message kind="error">{error}</Message>}
      {rows.length === 0 ? (
        <StoreFileForm disabled={isRunning} problems={problems} onUpload={upload} />
      ) : (
        <>
          {progress && (
            <div className="card" role="status">
              <p>
                Se adaugă magazinul {progress.done + 1} din {progress.total}. Nu închide fereastra.
              </p>
              <progress value={progress.done} max={progress.total} />
            </div>
          )}
          {(added > 0 || invited > 0) && (
            <Message kind="success">
              {[
                added > 0 && `Am adăugat ${countOf(added, 'magazin', 'magazine')}.`,
                invited > 0 && `Am trimis link la ${countOf(invited, 'responsabil', 'responsabili')}.`,
              ]
                .filter(Boolean)
                .join(' ')}
            </Message>
          )}
          {known > 0 && (
            <Message kind="info">
              {countOf(known, 'magazin era adăugat', 'magazine erau adăugate')} deja.
            </Message>
          )}
          {withOtherManager.length > 0 && (
            <Message kind="info">
              Nu am schimbat responsabilul la: {withOtherManager.map(({ name }) => name).join(', ')}.
              Îl alegi din „Modifică”, la magazin.
            </Message>
          )}
          {!progress && (
            <>
              {failed.length > 0 && (
                <section aria-label="Neadăugate">
                  <h2>Neadăugate ({failed.length})</h2>
                  <Button look="main" disabled={isRunning || openRow !== null} onClick={() => void run(retry)}>
                    Încearcă din nou
                  </Button>
                  <ul className="list">{failed.map(card)}</ul>
                </section>
              )}
              {unplaced.length > 0 && (
                <section aria-label="De pus pe hartă">
                  <h2>De pus pe hartă ({unplaced.length})</h2>
                  <ul className="list">{unplaced.map(card)}</ul>
                </section>
              )}
              <Button disabled={isRunning || openRow !== null} onClick={clear}>
                Alt fișier
              </Button>
            </>
          )}
        </>
      )}
    </>
  )
}
