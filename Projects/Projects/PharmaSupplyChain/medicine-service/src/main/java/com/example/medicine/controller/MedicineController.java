package com.example.medicine.controller;

import com.example.medicine.dto.MedicineRequest;
import com.example.medicine.entity.Medicine;
import com.example.medicine.service.MedicineService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/medicines")
public class MedicineController {

    private final MedicineService medicineService;

    public MedicineController(MedicineService medicineService) {
        this.medicineService = medicineService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Medicine createMedicine(@Valid @RequestBody MedicineRequest request) {
        return medicineService.create(request);
    }

    @GetMapping
    public List<Medicine> getAllMedicines(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category
    ) {
        return medicineService.findAll(search, category);
    }

    @GetMapping("/{id}")
    public Medicine getMedicineById(@PathVariable Long id) {
        return medicineService.findById(id);
    }

    @PutMapping("/{id}")
    public Medicine updateMedicine(@PathVariable Long id, @Valid @RequestBody MedicineRequest request) {
        return medicineService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMedicine(@PathVariable Long id) {
        medicineService.delete(id);
    }

    @PostMapping("/{id}/stock/reduce")
    public Medicine reduceStock(@PathVariable Long id, @RequestParam int quantity) {
        return medicineService.reduceStock(id, quantity);
    }

    @PostMapping("/{id}/stock/restore")
    public Medicine restoreStock(@PathVariable Long id, @RequestParam int quantity) {
        return medicineService.restoreStock(id, quantity);
    }
}
