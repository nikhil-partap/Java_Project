import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useDispatch } from 'react-redux'
import { saveNewListing } from '../store/slices/marketplaceSlice'
import { useAuth } from '../context/AuthContext'
import { FALLBACK_IMAGE } from '../data/seedState'
import ImageDropzone from '../components/ImageDropzone'
import './BuyerMarketplace.css'

const CATEGORY_OPTIONS = ['Books', 'Furniture', 'Electronics', 'Cycles', 'Accessories', 'Other']
const CONDITION_OPTIONS = ['Like New', 'Good', 'Fair']

export default function SellItemView() {
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const { currentUser, showToast } = useAuth()

  const [images, setImages] = useState([])
  const [formData, setFormData] = useState({
    title: '',
    category: 'Books',
    condition: 'Good',
    price: '',
    location: '',
    description: '',
  })
  const [errors, setErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)

  const handleChange = (e) => {
    const { name, value } = e.target
    setFormData((prev) => ({ ...prev, [name]: value }))
    if (errors[name]) {
      setErrors((prev) => ({ ...prev, [name]: '' }))
    }
  }

  const validate = () => {
    const next = {}
    if (formData.title.trim().length < 3) next.title = 'Item title must be at least 3 characters.'
    const priceNum = Number(formData.price)
    if (formData.price === '' || Number.isNaN(priceNum) || priceNum < 0 || priceNum > 100000) {
      next.price = 'Price must be between ₹0 and ₹1,00,000.'
    }
    if (formData.location.trim().length < 3) next.location = 'Pickup location must be at least 3 characters.'
    if (formData.description.trim().length < 10) next.description = 'Description must be at least 10 characters.'
    return next
  }

  const handleSubmit = async (e) => {
    e.preventDefault()

    const nextErrors = validate()
    setErrors(nextErrors)
    if (Object.keys(nextErrors).length > 0) {
      showToast('Please correct the highlighted errors before publishing.', 'error')
      return
    }

    setIsSubmitting(true)
    const primaryImage = images.length > 0 ? images[0] : FALLBACK_IMAGE
    const newListing = {
      id: `l-${Date.now()}`,
      ownerId: currentUser?.id || 'u-guest',
      title: formData.title.trim(),
      category: formData.category,
      condition: formData.condition,
      price: Number(formData.price),
      location: formData.location.trim(),
      description: formData.description.trim(),
      status: 'Available',
      createdAt: new Date().toISOString(),
      imageUrl: primaryImage,
      images: images.length > 0 ? images : [FALLBACK_IMAGE],
      buyerRequests: [],
    }

    const result = await dispatch(saveNewListing(newListing))
    setIsSubmitting(false)
    if (!result.success) {
      showToast(result.error, 'error')
      return
    }
    showToast('Listing published successfully to the campus marketplace!', 'success')
    navigate('/my-listings')
  }

  return (
    <section className="content-grid sell-view-grid">
      <div className="panel form-panel">
        <div className="panel-heading">
          <span className="step-number">01</span>
          <div>
            <p className="eyebrow">Item details</p>
            <h2>What are you selling?</h2>
          </div>
        </div>

        <form className="grid-form two-column" onSubmit={handleSubmit} noValidate>
          <ImageDropzone images={images} setImages={setImages} inputId="sell-image-upload-input" />

          <div className={`form-field full-width ${errors.title ? 'has-error' : ''}`}>
            <label htmlFor="sell-title" className="form-label">Item Title *</label>
            <input
              id="sell-title"
              name="title"
              className={`form-input ${errors.title ? 'input-error' : ''}`}
              value={formData.title}
              onChange={handleChange}
              placeholder="e.g. Engineering Mathematics Textbook Vol 1"
            />
            {errors.title && <span className="field-error-msg">{errors.title}</span>}
          </div>

          <div className="form-field">
            <label htmlFor="sell-category" className="form-label">Category *</label>
            <select
              id="sell-category"
              name="category"
              className="form-select"
              value={formData.category}
              onChange={handleChange}
            >
              {CATEGORY_OPTIONS.map((opt) => (
                <option key={opt} value={opt}>{opt}</option>
              ))}
            </select>
          </div>

          <div className="form-field">
            <label htmlFor="sell-condition" className="form-label">Condition *</label>
            <select
              id="sell-condition"
              name="condition"
              className="form-select"
              value={formData.condition}
              onChange={handleChange}
            >
              {CONDITION_OPTIONS.map((opt) => (
                <option key={opt} value={opt}>{opt}</option>
              ))}
            </select>
          </div>

          <div className={`form-field ${errors.price ? 'has-error' : ''}`}>
            <label htmlFor="sell-price" className="form-label">Price (INR ₹) *</label>
            <input
              id="sell-price"
              name="price"
              type="number"
              min="1"
              className={`form-input ${errors.price ? 'input-error' : ''}`}
              value={formData.price}
              onChange={handleChange}
              placeholder="e.g. 450"
            />
            {errors.price && <span className="field-error-msg">{errors.price}</span>}
          </div>

          <div className={`form-field ${errors.location ? 'has-error' : ''}`}>
            <label htmlFor="sell-location" className="form-label">Pickup Location *</label>
            <input
              id="sell-location"
              name="location"
              className={`form-input ${errors.location ? 'input-error' : ''}`}
              value={formData.location}
              onChange={handleChange}
              placeholder="e.g. Hostel C Common Room / Library"
            />
            {errors.location && <span className="field-error-msg">{errors.location}</span>}
          </div>

          <div className={`form-field full-width ${errors.description ? 'has-error' : ''}`}>
            <div className="field-header">
              <label htmlFor="sell-desc" className="form-label">Description *</label>
              <span className="char-counter">{formData.description.length} / 600</span>
            </div>
            <textarea
              id="sell-desc"
              name="description"
              rows={4}
              maxLength={600}
              className={`form-textarea ${errors.description ? 'input-error' : ''}`}
              value={formData.description}
              onChange={handleChange}
              placeholder="Mention item age, condition details, and any accessories included."
            />
            {errors.description && <span className="field-error-msg">{errors.description}</span>}
          </div>

          <div className="full-width form-actions-row">
            <button type="submit" className="btn btn-primary btn-lg" disabled={isSubmitting}>
              {isSubmitting ? 'Publishing...' : 'Publish Listing'}
            </button>
          </div>
        </form>
      </div>

      <aside className="seller-tip panel">
        <span className="tip-icon">✦</span>
        <h3>A good listing sells faster</h3>
        <p>Use high-contrast photos, set a student-friendly price, and specify a safe campus pickup point.</p>
        <div className="tip-preview">
          <span>Security Notice</span>
          <strong>All deals are verified peer-to-peer on campus grounds.</strong>
        </div>
      </aside>
    </section>
  )
}
