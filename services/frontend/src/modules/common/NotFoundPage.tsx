import { Button, Container, Typography } from "@mui/material";
import { Link as RouterLink } from "react-router-dom";

export default function NotFoundPage() {
  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 4, sm: 6 } }}>
      <Typography variant="h4" component="h1" gutterBottom>Page not found</Typography>
      <Button component={RouterLink} to="/" variant="contained">Go home</Button>
    </Container>
  );
}