import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import type { PageInfo } from '../../api/types'

export default function Pagination({
  data,
  onPageChange,
  onSizeChange,
}: {
  data: PageInfo
  onPageChange: (page: number) => void
  onSizeChange?: (size: number) => void
}) {
  return (
    <div className="device-pagination">
      {onSizeChange && (
        <label className="device-select">
          Pe pagină
          <select
            value={data.size}
            onChange={(event) => onSizeChange(Number(event.target.value))}
          >
            <option value={10}>10 înregistrări</option>
            <option value={20}>20 înregistrări</option>
            <option value={50}>50 înregistrări</option>
          </select>
        </label>
      )}
      <span>
        Pagina {data.totalPages ? data.page + 1 : 0} din {data.totalPages}
      </span>
      <div className="device-page-buttons">
        <button
          type="button"
          onClick={() => onPageChange(data.page - 1)}
          disabled={data.page === 0}
          aria-label="Pagina anterioară"
        >
          <ArrowBackRounded />
        </button>
        <button
          type="button"
          onClick={() => onPageChange(data.page + 1)}
          disabled={data.page + 1 >= data.totalPages}
          aria-label="Pagina următoare"
        >
          <ArrowForwardRounded />
        </button>
      </div>
    </div>
  )
}
