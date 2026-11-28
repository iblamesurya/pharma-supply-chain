package com.example.medicine.service;

import com.example.medicine.dto.MedicineRequest;
import com.example.medicine.entity.Medicine;
import com.example.medicine.exception.InsufficientStockException;
import com.example.medicine.exception.MedicineNotFoundException;
import com.example.medicine.repository.MedicineRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MedicineService {

    private final MedicineRepository medicineRepository;

    public MedicineService(MedicineRepository medicineRepository) {
        this.medicineRepository = medicineRepository;
    }

    @Transactional(readOnly = true)
    public List<Medicine> findAll(String search, String category) {
        List<Medicine> all = medicineRepository.findAll();
        String searchTerm = search == null ? "" : search.trim().toLowerCase();
        String categoryFilter = category == null ? "" : category.trim().toLowerCase();

        if (searchTerm.isEmpty() && categoryFilter.isEmpty()) {
            return all;
        }

        return all.stream()
                .filter(medicine -> matchesCategory(medicine, categoryFilter))
                .filter(medicine -> matchesSearch(medicine, searchTerm))
                .toList();
    }

    @Transactional(readOnly = true)
    public Medicine findById(Long id) {
        return medicineRepository.findById(id)
                .orElseThrow(() -> new MedicineNotFoundException("Medicine not found"));
    }

    @Transactional
    public Medicine create(MedicineRequest request) {
        Medicine medicine = new Medicine();
        applyRequest(medicine, request);
        return medicineRepository.save(medicine);
    }

    @Transactional
    public Medicine update(Long id, MedicineRequest request) {
        Medicine existing = findById(id);
        applyRequest(existing, request);
        return medicineRepository.save(existing);
    }

    @Transactional
    public void delete(Long id) {
        Medicine existing = findById(id);
        medicineRepository.delete(existing);
    }

    @Transactional
    public Medicine reduceStock(Long id, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
        if (!medicineRepository.existsById(id)) {
            throw new MedicineNotFoundException("Medicine not found");
        }
        if (medicineRepository.reduceStock(id, quantity) != 1) {
            throw new InsufficientStockException("Insufficient stock");
        }
        return findById(id);
    }

    @Transactional
    public Medicine restoreStock(Long id, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
        if (!medicineRepository.existsById(id)) {
            throw new MedicineNotFoundException("Medicine not found");
        }
        medicineRepository.restoreStock(id, quantity);
        return findById(id);
    }

    private void applyRequest(Medicine medicine, MedicineRequest request) {
        medicine.setName(request.name().trim());
        medicine.setDescription(request.description() == null ? "" : request.description().trim());
        medicine.setCategory(request.category().trim());
        medicine.setPrice(request.price());
        medicine.setStock(request.stock());
        medicine.setPrescriptionRequired(request.prescriptionRequired());
        medicine.setManufacturer(request.manufacturer().trim());
    }

    private boolean matchesCategory(Medicine medicine, String categoryFilter) {
        if (categoryFilter.isEmpty()) {
            return true;
        }
        return medicine.getCategory() != null
                && medicine.getCategory().trim().toLowerCase().equals(categoryFilter);
    }

    private boolean matchesSearch(Medicine medicine, String searchTerm) {
        if (searchTerm.isEmpty()) {
            return true;
        }
        return containsIgnoreCase(medicine.getName(), searchTerm)
                || containsIgnoreCase(medicine.getDescription(), searchTerm)
                || containsIgnoreCase(medicine.getCategory(), searchTerm)
                || containsIgnoreCase(medicine.getManufacturer(), searchTerm);
    }

    private boolean containsIgnoreCase(String value, String term) {
        return value != null && value.toLowerCase().contains(term);
    }
}
