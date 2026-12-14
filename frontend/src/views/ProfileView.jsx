import { useState } from 'react'
import { useAuth } from '../context/AuthContext'

export default function ProfileView() {
  const { currentUser, updateProfile, showToast } = useAuth()

  const [formData, setFormData] = useState({
    name: currentUser?.name || '',
    email: currentUser?.email || '',
    phone: currentUser?.phone || '',
    password: currentUser?.password || '',
    department: currentUser?.department || '',
    year: currentUser?.year || '',
    bio: currentUser?.bio || '',
  })
  const [errors, setErrors] = useState({})
  const [isSaving, setIsSaving] = useState(false)

  const initials = (currentUser?.name || 'U')
    .split(' ')
    .map((part) => part.charAt(0))
    .join('')
    .slice(0, 2)
    .toUpperCase()

  const handleChange = (e) => {
    const { name, value } = e.target
    setFormData((prev) => ({ ...prev, [name]: value }))
    if (errors[name]) {
      setErrors((prev) => ({ ...prev, [name]: '' }))
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()

    const next = {}
    if (formData.name.trim().length < 2) next.name = 'Full name must be at least 2 characters.'
    if (!formData.email.trim().includes('@')) next.email = 'Please enter a valid email address.'
    if (formData.phone.trim() && formData.phone.trim().length < 10) {
      next.phone = 'Enter a valid phone number (at least 10 digits).'
    }

    setErrors(next)
    if (Object.keys(next).length > 0) {
      showToast('Please fix the errors in your profile details.', 'error')
      return
    }

    setIsSaving(true)
    await updateProfile({
      name: formData.name.trim(),
      email: formData.email.trim().toLowerCase(),
      phone: formData.phone.trim(),
      password: formData.password,
      department: formData.department.trim(),
      year: formData.year.trim(),
      bio: formData.bio.trim(),
    })
    setIsSaving(false)
  }

  return (
    <section className="profile-layout">
      <aside className="profile-card panel">
        <div className="profile-avatar">{initials}</div>
        <h2>{currentUser?.name}</h2>
        <p>{currentUser?.email}</p>
        <span className="profile-role">{currentUser?.mode} account</span>
        <div className="profile-facts">
          <div>
            <span>Department</span>
            <strong>{currentUser?.department || 'Not specified'}</strong>
          </div>
          <div>
            <span>Year</span>
            <strong>{currentUser?.year || 'Not specified'}</strong>
          </div>
          <div>
            <span>Role</span>
            <strong className="badge-highlight">{currentUser?.role}</strong>
          </div>
        </div>
      </aside>

      <div className="panel form-panel">
        <div className="panel-heading">
          <div>
            <p className="eyebrow">Personal details</p>
            <h2>Edit your profile</h2>
          </div>
        </div>

        <form className="grid-form two-column" onSubmit={handleSubmit} noValidate>
          <div className={`form-field ${errors.name ? 'has-error' : ''}`}>
            <label htmlFor="prof-name" className="form-label">Full Name *</label>
            <input
              id="prof-name"
              name="name"
              className={`form-input ${errors.name ? 'input-error' : ''}`}
              value={formData.name}
              onChange={handleChange}
            />
            {errors.name && <span className="field-error-msg">{errors.name}</span>}
          </div>

          <div className={`form-field ${errors.email ? 'has-error' : ''}`}>
            <label htmlFor="prof-email" className="form-label">Campus Email *</label>
            <input
              id="prof-email"
              name="email"
              type="email"
              className={`form-input ${errors.email ? 'input-error' : ''}`}
              value={formData.email}
              onChange={handleChange}
            />
            {errors.email && <span className="field-error-msg">{errors.email}</span>}
          </div>

          <div className={`form-field ${errors.phone ? 'has-error' : ''}`}>
            <label htmlFor="prof-phone" className="form-label">Phone Number</label>
            <input
              id="prof-phone"
              name="phone"
              className={`form-input ${errors.phone ? 'input-error' : ''}`}
              value={formData.phone}
              onChange={handleChange}
              placeholder="+91 98765 43210"
            />
            {errors.phone && <span className="field-error-msg">{errors.phone}</span>}
          </div>

          <div className="form-field">
            <label htmlFor="prof-pass" className="form-label">Password *</label>
            <input
              id="prof-pass"
              name="password"
              type="password"
              className="form-input"
              value={formData.password}
              onChange={handleChange}
            />
          </div>

          <div className="form-field">
            <label htmlFor="prof-dept" className="form-label">Department</label>
            <input
              id="prof-dept"
              name="department"
              className="form-input"
              value={formData.department}
              onChange={handleChange}
              placeholder="e.g. Computer Science & Engineering"
            />
          </div>

          <div className="form-field">
            <label htmlFor="prof-year" className="form-label">Year of Study</label>
            <input
              id="prof-year"
              name="year"
              className="form-input"
              value={formData.year}
              onChange={handleChange}
              placeholder="e.g. 3rd Year"
            />
          </div>

          <div className="form-field full-width">
            <label htmlFor="prof-bio" className="form-label">Bio / Hostel Info</label>
            <textarea
              id="prof-bio"
              name="bio"
              rows={3}
              className="form-textarea"
              value={formData.bio}
              onChange={handleChange}
              placeholder="Hostel block, room area, or best times to meet on campus."
            />
          </div>

          <div className="full-width form-actions-row">
            <button type="submit" className="btn btn-primary btn-md" disabled={isSaving}>
              {isSaving ? 'Saving...' : 'Save Profile Changes'}
            </button>
          </div>
        </form>
      </div>
    </section>
  )
}
