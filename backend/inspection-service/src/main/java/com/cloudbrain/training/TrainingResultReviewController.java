package com.cloudbrain.training;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/training/cases/{id}/stages/3/review")
public class TrainingResultReviewController {
    private final CurrentDoctorService doctors;
    private final TrainingResultReviewService reviews;
    public TrainingResultReviewController(CurrentDoctorService doctors,TrainingResultReviewService reviews) {
        this.doctors=doctors;this.reviews=reviews;
    }
    @GetMapping public Result<TrainingResultReviewService.View> get(@RequestHeader("Authorization") String auth,@PathVariable Long id) {
        return Result.success(reviews.get(doctors.requireDoctor(auth),id));
    }
    @PostMapping public Result<TrainingResultReviewService.View> generate(@RequestHeader("Authorization") String auth,@PathVariable Long id) {
        return Result.success(reviews.generate(doctors.requireDoctor(auth),id));
    }
}
