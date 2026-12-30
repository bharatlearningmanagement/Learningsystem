import { Button, Container, Typography } from "@mui/material";
import { Link as RouterLink } from "react-router-dom";

export default function ForbiddenPage() {
  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 4, sm: 6 } }}>
      <Typography variant="h4" component="h1" gutterBottom>Access denied</Typography>
      <Typography sx={{ mb: 3 }}>You do not have permission to open this page.</Typography>
      <Button component={RouterLink} to="/" variant="contained">Go to my home page</Button>
    </Container>
  );
}