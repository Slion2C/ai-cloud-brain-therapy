import {
  fetchPharmacyDispenseList, confirmPharmacyDispense,
  fetchPharmacyReturnList, confirmPharmacyReturn,
  fetchPharmacyInventory, updatePharmacyInventory,
  fetchPharmacyTransactions,
} from '@/api/client'

export function useDoctorPharmacy() {
  return {
    fetchPharmacyDispenseList, confirmPharmacyDispense,
    fetchPharmacyReturnList, confirmPharmacyReturn,
    fetchPharmacyInventory, updatePharmacyInventory,
    fetchPharmacyTransactions,
  }
}
