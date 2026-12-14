import { useState, useEffect, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import { useSelector } from 'react-redux'
import { selectAvailableListings } from '../store/slices/marketplaceSlice'
import { useAuth } from '../context/AuthContext'
import Brand from '../components/Brand'
import ListingCard from '../components/ListingCard'

export default function GuestPage() {
  const navigate = useNavigate()
  const { login, register, isAuthenticated, users } = useAuth()
  const listings = useSelector(selectAvailableListings)

  const [authMode, setAuthMode] = useState('login')
  const [formData, setFormData] = useState({ email: '', password: '', name: '' })
  const [errors, setErrors] = useState({})
  const [isLoading, setIsLoading] = useState(false)

  const scrollToTopBtnRef = useRef(null)

  useEffect(() => {
    if (isAuthenticated) {
      navigate('/marketplace', { replace: true })
    }
  }, [isAuthenticated, navigate])

  useEffect(() => {
    const btn = scrollToTopBtnRef.current
    if (!btn) return
    const handleScroll = () => {
      btn.style.display = window.scrollY > 300 ? 'block' : 'none'
    }
    window.addEventListener('scroll', handleScroll)
    return () => window.removeEventListener('scroll', handleScroll)
  }, [])

  const handleChange = (e) => {
    const { name, value } = e.target
    setFormData((prev) => ({ ...prev, [name]: value }))
    if (errors[name]) {
      setErrors((prev) => ({ ...prev, [name]: '' }))
    }
  }

  const validate = () => {
    const next = {}
    const email = formData.email.trim()
    if (!email) next.email = 'Email address is required.'
    else if (!email.includes('@') || !email.includes('.')) next.email = 'Please enter a valid email address.'

    if (!formData.password) next.password = 'Password is required.'
    else if (formData.password.length < 6) next.password = 'Password must be at least 6 characters long.'
    return next
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    const nextErrors = validate()
    setErrors(nextErrors)
    if (nextErrors.email || nextErrors.password) return

    setIsLoading(true)
    const res =
      authMode === 'login'
        ? await login(formData.email, formData.password)
        : await register({
            name: formData.name || formData.email.split('@')[0],
            email: formData.email,
            password: formData.password,
          })
    setIsLoading(false)
    if (res.success) navigate('/marketplace')
  }

  const handleQuickLogin = async (email, password) => {
    setIsLoading(true)
    const res = await login(email, password)
    setIsLoading(false)
    if (res.success) navigate('/marketplace')
  }

  return (
    <div className="guest-page">
      <header className="guest-header">
        <Brand />
        <span className="campus-badge">Chitkara University Campus Edition</span>
      </header>

      <main className="guest-main">
        <section className="guest-hero">
          <div className="hero-copy">
            <p className="eyebrow">Your campus. Your marketplace.</p>
            <h1>Great finds are closer than you think.</h1>
            <p className="lead">
              Buy and sell engineering books, cycles, electronics, and hostel essentials directly with fellow students across campus.
            </p>
            <div className="trust-row">
              <span><strong>{listings.length}</strong> live listings</span>
              <span><strong>{users?.length || 5}</strong> students</span>
              <span><strong>₹</strong> student prices</span>
            </div>

            <div className="demo-accounts-card">
              <span className="demo-label">Demo Accounts:</span>
              <div className="demo-buttons-group">
                <button
                  type="button"
                  className="demo-btn"
                  onClick={() => handleQuickLogin('ananya@campus.edu', 'password123')}
                >
                  Student Buyer
                </button>
                <button
                  type="button"
                  className="demo-btn"
                  onClick={() => handleQuickLogin('aarav@campus.edu', 'password123')}
                >
                  Student Seller
                </button>
                <button
                  type="button"
                  className="demo-btn demo-btn-admin"
                  onClick={() => handleQuickLogin('nikhilpartapsingh@gmail.com', 'password123')}
                >
                  Admin Account
                </button>
              </div>
            </div>
          </div>

          <section className="auth-card" aria-label="Account access">
            <p className="eyebrow">{authMode === 'login' ? 'Welcome back' : 'Join the marketplace'}</p>
            <h2>{authMode === 'login' ? 'Sign in to continue' : 'Create your account'}</h2>
            <p className="auth-subtitle">
              {authMode === 'login'
                ? 'Use your campus account to buy and sell.'
                : 'Start discovering deals from students nearby.'}
            </p>

            <form className="form-stack" onSubmit={handleSubmit} noValidate>
              {authMode === 'register' && (
                <div className="form-field">
                  <label htmlFor="field-name" className="form-label">Your Name</label>
                  <input
                    id="field-name"
                    name="name"
                    type="text"
                    className="form-input"
                    value={formData.name}
                    onChange={handleChange}
                    placeholder="e.g. Nikhil Partap"
                  />
                </div>
              )}

              <div className={`form-field ${errors.email ? 'has-error' : ''}`}>
                <label htmlFor="field-email" className="form-label">
                  Campus Email <span className="required-asterisk">*</span>
                </label>
                <input
                  id="field-email"
                  name="email"
                  type="email"
                  className={`form-input ${errors.email ? 'input-error' : ''}`}
                  value={formData.email}
                  onChange={handleChange}
                  placeholder="name@campus.edu"
                  autoComplete="email"
                />
                {errors.email && <span className="field-error-msg">{errors.email}</span>}
              </div>

              <div className={`form-field ${errors.password ? 'has-error' : ''}`}>
                <label htmlFor="field-password" className="form-label">
                  Password <span className="required-asterisk">*</span>
                </label>
                <input
                  id="field-password"
                  name="password"
                  type="password"
                  className={`form-input ${errors.password ? 'input-error' : ''}`}
                  value={formData.password}
                  onChange={handleChange}
                  placeholder="••••••••"
                  autoComplete={authMode === 'login' ? 'current-password' : 'new-password'}
                />
                {errors.password && <span className="field-error-msg">{errors.password}</span>}
              </div>

              <button
                type="submit"
                disabled={isLoading}
                className="btn btn-primary btn-lg full-button"
              >
                {isLoading ? 'Please wait...' : authMode === 'login' ? 'Sign In' : 'Create Account'}
              </button>
            </form>

            <button
              type="button"
              className="auth-switch"
              onClick={() => {
                setAuthMode(authMode === 'login' ? 'register' : 'login')
                setErrors({})
              }}
            >
              {authMode === 'login' ? 'New here? Create an account' : 'Already registered? Sign in'}
            </button>
          </section>
        </section>

        <section className="guest-listings">
          <div className="section-heading">
            <div>
              <p className="eyebrow">Fresh on campus</p>
              <h2>See what students are selling</h2>
            </div>
            <span className="muted-note">Sign in to contact a seller or add to cart</span>
          </div>
          <div className="listing-grid">
            {listings.map((listing) => (
              <ListingCard key={listing.id} listing={listing} />
            ))}
          </div>
        </section>
      </main>

      <button
        ref={scrollToTopBtnRef}
        onClick={() => window.scrollTo({ top: 0, behavior: 'smooth' })}
        className="scroll-to-top-btn"
        style={{ display: 'none' }}
        aria-label="Scroll to top"
      >
        ↑ Top
      </button>
    </div>
  )
}
