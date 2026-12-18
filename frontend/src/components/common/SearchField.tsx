import { useId, useState } from 'react'
import type { FormEvent } from 'react'
import SearchRounded from '@mui/icons-material/SearchRounded'
import CloseRounded from '@mui/icons-material/CloseRounded'

export default function SearchField({
  label,
  placeholder,
  onSearch,
  disabled = false,
}: {
  label: string
  placeholder: string
  onSearch: (value: string) => void
  disabled?: boolean
}) {
  const id = useId()
  const [value, setValue] = useState('')

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    onSearch(value.trim())
  }

  function clear() {
    setValue('')
    onSearch('')
  }

  return (
    <form
      className="resource-search"
      role="search"
      aria-label={label}
      onSubmit={submit}
    >
      <label className="sr-only" htmlFor={id}>
        {label}
      </label>
      <input
        id={id}
        type="search"
        value={value}
        placeholder={placeholder}
        maxLength={100}
        autoComplete="off"
        disabled={disabled}
        onChange={(event) => {
          setValue(event.target.value)
          if (!event.target.value) onSearch('')
        }}
      />
      {value && (
        <button
          type="button"
          className="device-refresh"
          aria-label="Șterge căutarea"
          onClick={clear}
          disabled={disabled}
        >
          <CloseRounded />
        </button>
      )}
      <button
        type="submit"
        className="button button--secondary"
        disabled={disabled}
      >
        <SearchRounded /> Caută
      </button>
    </form>
  )
}
