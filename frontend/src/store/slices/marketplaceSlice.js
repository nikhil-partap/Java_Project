import { createSlice } from '@reduxjs/toolkit'
import { loadState } from '../../lib/storage'
import { FALLBACK_IMAGE, STORAGE_KEY } from '../../data/seedState'
import * as api from '../../lib/api'

const initialAppState = loadState()

const initialState = {
  listings: initialAppState.listings || [],
  purchaseHistory: initialAppState.purchaseHistory || [],
  isLoading: false,
  error: null,
}

function syncToLocalStorage(listings, purchaseHistory) {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    const existing = raw ? JSON.parse(raw) : {}
    localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        ...existing,
        listings,
        purchaseHistory,
      }),
    )
  } catch (e) {
    console.warn('Sync to localStorage failed:', e)
  }
}

export const marketplaceSlice = createSlice({
  name: 'marketplace',
  initialState,
  reducers: {
    addListing: (state, action) => {
      state.listings.unshift(action.payload)
      syncToLocalStorage(state.listings, state.purchaseHistory)
    },
    updateListing: (state, action) => {
      const updated = action.payload
      const index = state.listings.findIndex((item) => item.id === updated.id)
      if (index !== -1) {
        state.listings[index] = { ...state.listings[index], ...updated }
        syncToLocalStorage(state.listings, state.purchaseHistory)
      }
    },
    deleteListing: (state, action) => {
      const idToDelete = action.payload
      state.listings = state.listings.filter((item) => item.id !== idToDelete)
      syncToLocalStorage(state.listings, state.purchaseHistory)
    },
    markListingSold: (state, action) => {
      const { listingId, buyerId } = action.payload
      const listing = state.listings.find((item) => item.id === listingId)
      if (listing) {
        listing.status = 'Sold'
        const purchaseRecord = {
          id: `p-${Date.now()}`,
          listingId: listing.id,
          title: listing.title,
          price: listing.price,
          sellerId: listing.ownerId,
          buyerId: buyerId || (listing.buyerRequests[0]?.buyerId ?? 'unknown'),
          purchasedAt: new Date().toISOString(),
          imageUrl: listing.imageUrl,
        }
        state.purchaseHistory.unshift(purchaseRecord)
        syncToLocalStorage(state.listings, state.purchaseHistory)
      }
    },
    addBuyerRequest: (state, action) => {
      const { listingId, request } = action.payload
      const listing = state.listings.find((item) => item.id === listingId)
      if (listing) {
        if (!Array.isArray(listing.buyerRequests)) {
          listing.buyerRequests = []
        }
        listing.buyerRequests.unshift(request)
        if (listing.status === 'Available') {
          listing.status = 'Pending'
        }
        syncToLocalStorage(state.listings, state.purchaseHistory)
      }
    },
    // Replace everything with fresh data from the backend (GET /api/state)
    setMarketplaceData: (state, action) => {
      const { listings, purchaseHistory } = action.payload
      state.listings = (listings || []).map((listing) => ({
        ...listing,
        buyerRequests: Array.isArray(listing.buyerRequests) ? listing.buyerRequests : [],
        imageUrl: listing.imageUrl || FALLBACK_IMAGE,
        images: Array.isArray(listing.images) && listing.images.length > 0
          ? listing.images
          : [listing.imageUrl || FALLBACK_IMAGE],
        status: listing.status || 'Available',
      }))
      state.purchaseHistory = purchaseHistory || []
      syncToLocalStorage(state.listings, state.purchaseHistory)
    },
    // Apply a purchase record returned by POST /api/listings/{id}/purchase
    applyPurchase: (state, action) => {
      const purchase = action.payload
      const listing = state.listings.find((item) => item.id === purchase.listingId)
      if (listing) listing.status = 'Sold'
      state.purchaseHistory.unshift(purchase)
      syncToLocalStorage(state.listings, state.purchaseHistory)
    },
    setLoading: (state, action) => {
      state.isLoading = action.payload
    },
    setError: (state, action) => {
      state.error = action.payload
    },
  },
})

export const {
  addListing,
  updateListing,
  deleteListing,
  markListingSold,
  addBuyerRequest,
  setMarketplaceData,
  applyPurchase,
  setLoading,
  setError,
} = marketplaceSlice.actions

// ---- Thunks: try the Java backend first, fall back to local Redux/localStorage when offline ----
export function saveNewListing(listing) {
  return async (dispatch) => {
    try {
      const saved = await api.createListing(listing)
      dispatch(addListing(saved))
      return { success: true }
    } catch (err) {
      if (err.offline) {
        dispatch(addListing(listing))
        return { success: true, offline: true }
      }
      return { success: false, error: err.message }
    }
  }
}

export function saveListingEdit(id, fields) {
  return async (dispatch) => {
    try {
      const saved = await api.updateListing(id, fields)
      dispatch(updateListing(saved))
      return { success: true }
    } catch (err) {
      if (err.offline) {
        dispatch(updateListing({ id, ...fields }))
        return { success: true, offline: true }
      }
      return { success: false, error: err.message }
    }
  }
}

export function removeListing(id) {
  return async (dispatch) => {
    try {
      await api.deleteListing(id)
      dispatch(deleteListing(id))
      return { success: true }
    } catch (err) {
      if (err.offline) {
        dispatch(deleteListing(id))
        return { success: true, offline: true }
      }
      return { success: false, error: err.message }
    }
  }
}

export function sendBuyerRequest({ listingId, request }) {
  return async (dispatch) => {
    try {
      const savedListing = await api.addBuyerRequest(listingId, request)
      dispatch(updateListing(savedListing))
      return { success: true }
    } catch (err) {
      if (err.offline) {
        dispatch(addBuyerRequest({ listingId, request }))
        return { success: true, offline: true }
      }
      return { success: false, error: err.message }
    }
  }
}

// On 409 (already sold) the error message is returned and nothing is marked sold.
export function purchaseListing({ listingId, buyerId }) {
  return async (dispatch) => {
    try {
      const purchase = await api.purchaseListing(listingId, buyerId)
      dispatch(applyPurchase(purchase))
      return { success: true }
    } catch (err) {
      if (err.offline) {
        dispatch(markListingSold({ listingId, buyerId }))
        return { success: true, offline: true }
      }
      return { success: false, error: err.message }
    }
  }
}

// Selectors
export const selectAllListings = (state) => state.marketplace.listings
export const selectAvailableListings = (state) =>
  state.marketplace.listings.filter((item) => item.status === 'Available')
export const selectListingById = (listingId) => (state) =>
  state.marketplace.listings.find((item) => item.id === listingId)
export const selectMyListings = (userId) => (state) =>
  userId ? state.marketplace.listings.filter((item) => item.ownerId === userId) : []
export const selectPurchaseHistory = (state) => state.marketplace.purchaseHistory
export const selectIsLoading = (state) => state.marketplace.isLoading

export default marketplaceSlice.reducer
