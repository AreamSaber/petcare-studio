import { httpDelete, httpGet, httpPost, httpPut } from './http'
import type { Pet, PetAlertTag, PetAlertTagPayload, PetSavePayload } from '@/types/models'

export function listMyPetsApi(): Promise<Pet[]> {
  return httpGet<Pet[]>('/pets')
}

export function createPetApi(payload: PetSavePayload): Promise<Pet> {
  return httpPost<Pet>('/pets', payload)
}

export function getPetDetailApi(petId: number): Promise<Pet> {
  return httpGet<Pet>(`/pets/${petId}`)
}

export function updatePetApi(petId: number, payload: PetSavePayload): Promise<Pet> {
  return httpPut<Pet>(`/pets/${petId}`, payload)
}

export function deletePetApi(petId: number): Promise<void> {
  return httpDelete<void>(`/pets/${petId}`)
}

export function addPetAlertTagApi(
  petId: number,
  payload: PetAlertTagPayload
): Promise<PetAlertTag> {
  return httpPost<PetAlertTag>(`/pets/${petId}/alert-tags`, payload)
}

export function deletePetAlertTagApi(petId: number, tagId: number): Promise<void> {
  return httpDelete<void>(`/pets/${petId}/alert-tags/${tagId}`)
}
